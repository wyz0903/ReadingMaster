package app.shanye.reader;

import org.junit.Test;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import static org.junit.Assert.*;

public class UpdaterTest {
    @Test public void semverComparisonHandlesPrefixPaddingAndPrerelease() {
        assertEquals(0, Updater.compareVersions("1.1.1", "v1.1.1"));
        assertEquals(0, Updater.compareVersions("V1.1", "1.1.0"));
        assertEquals(0, Updater.compareVersions("1.1.1+build.42", "1.1.1"));

        assertTrue(Updater.isNewer("1.1.1", "1.1.2"));
        assertTrue(Updater.isNewer("1.1.1", "v1.2.0"));
        assertTrue(Updater.isNewer("1.1.9", "1.1.10"));
        assertTrue(Updater.isNewer("1.9.9", "2.0.0"));
        assertTrue(Updater.isNewer("1.2.0-beta.1", "1.2.0"));
        assertTrue(Updater.isNewer("1.2.0-alpha.1", "1.2.0-beta.1"));
        assertTrue(Updater.isNewer("1.2.0-beta.2", "1.2.0-beta.11"));

        assertFalse(Updater.isNewer("1.1.1", "1.1.1"));
        assertFalse(Updater.isNewer("1.1.1", "v1.1.0"));
        assertFalse(Updater.isNewer("1.2.0", "1.2.0-rc.1"));
        assertFalse(Updater.isNewer("1.1.1", ""));
        assertFalse(Updater.isNewer("1.1.1", "invalid"));
    }

    @Test public void parseReleaseExtractsVersionNotesAndPreferredApkAsset() throws Exception {
        String payload = """
            {
              "tag_name": "v1.2.0",
              "name": "ReadingMaster 1.2.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/wyz0903/ReadingMaster/releases/tag/v1.2.0",
              "body": "- 新增手动检查更新\\r\\n- 修复\\"章节\\"解析\\u3002\\r\\n\\r\\n\\r\\n感谢使用！",
              "assets": [
                {
                  "name": "SHA256SUMS.txt",
                  "browser_download_url": "https://github.com/wyz0903/ReadingMaster/releases/download/v1.2.0/SHA256SUMS.txt"
                },
                {
                  "name": "debug.apk",
                  "browser_download_url": "https://github.com/wyz0903/ReadingMaster/releases/download/v1.2.0/debug.apk"
                },
                {
                  "name": "ReadingMaster-1.2.0-android.apk",
                  "browser_download_url": "https://github.com/wyz0903/ReadingMaster/releases/download/v1.2.0/ReadingMaster-1.2.0-android.apk"
                }
              ]
            }
            """;
        Updater.Release release = Updater.parseRelease(payload);
        assertEquals("v1.2.0", release.tag);
        assertEquals("1.2.0", release.version);
        assertEquals("ReadingMaster 1.2.0", release.name);
        assertFalse(release.draft);
        assertFalse(release.prerelease);
        assertEquals("https://github.com/wyz0903/ReadingMaster/releases/tag/v1.2.0", release.htmlUrl);
        assertEquals("ReadingMaster-1.2.0-android.apk", release.apkName);
        assertEquals("https://github.com/wyz0903/ReadingMaster/releases/download/v1.2.0/ReadingMaster-1.2.0-android.apk", release.apkUrl);
        assertEquals(release.apkUrl, release.downloadUrl());
        assertEquals("- 新增手动检查更新\n- 修复\"章节\"解析。\n\n感谢使用！", release.briefNotes(600));
        assertTrue(release.briefNotes(10).endsWith("…"));
    }

    @Test public void parseReleaseFallsBackWhenNoApkOrUnsafeUrl() throws Exception {
        String payload = """
            {
              "tag_name": "v1.3.0",
              "html_url": "javascript:alert(1)",
              "body": null,
              "assets": [
                {
                  "name": "ReadingMaster-1.3.0.apk",
                  "browser_download_url": "http://example.com/insecure.apk"
                }
              ]
            }
            """;
        Updater.Release release = Updater.parseRelease(payload);
        assertEquals("1.3.0", release.version);
        assertEquals(Updater.RELEASES_URL, release.htmlUrl);
        assertNull(release.apkUrl);
        assertEquals(Updater.RELEASES_URL, release.downloadUrl());
        assertEquals("", release.briefNotes(200));
    }

    @Test public void parseReleaseRejectsInvalidJsonOrMissingVersion() {
        assertThrows(IOException.class, () -> Updater.parseRelease(""));
        assertThrows(IOException.class, () -> Updater.parseRelease("{bad json"));
        assertThrows(IOException.class, () -> Updater.parseRelease("{\"tag_name\": \"nightly\"}"));
        assertThrows(IOException.class, () -> Updater.parseRelease("[]"));
    }

    @Test public void rejectWrongOriginWrongVersionAndExcessiveNesting() throws Exception {
        String name="ReadingMaster-1.2.0-android.apk";
        String link=Updater.RELEASES_URL+"/download/v1.2.0/"+name;
        for(String url : new String[]{link.replace("github.com","github.com.example"),
                link.replace("v1.2.0","v1.0.0"), link.replace("wyz0903","other"), link+"/../wrong.apk",link+"?x"}) {
            Updater.Release r=Updater.parseRelease("""
                {"tag_name":"v1.2.0","html_url":"https://example.org","assets":[
                 {"name":"%s","browser_download_url":"%s"}]}
                """.formatted(name,url));
            assertNull(r.apkUrl);
            assertEquals(Updater.RELEASES_URL,r.downloadUrl());
        }
        assertThrows(IOException.class,()->Updater.parseRelease("[".repeat(2048)+"0"+"]".repeat(2048)));
        assertThrows(IOException.class,()->Updater.parseRelease("{\"tag_name\":\"v1.2.0+../bad\"}"));
    }
    @Test public void errorDescriptionsAreFriendly() {
        assertEquals("无法连接网络，请检查网络后重试", Updater.describeError(new UnknownHostException("api.github.com")));
        assertEquals("连接超时，请稍后重试", Updater.describeError(new SocketTimeoutException("timeout")));
        assertEquals("尚未找到已发布的版本", Updater.describeError(new IOException("尚未找到已发布的版本")));
        assertEquals("检查更新失败，请稍后重试", Updater.describeError(new IOException("raw english failure")));
    }
}
