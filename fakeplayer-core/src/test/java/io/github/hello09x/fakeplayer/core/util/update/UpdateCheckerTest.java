package io.github.hello09x.fakeplayer.core.util.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

class UpdateCheckerTest {

  private static final Gson gson = new Gson();

  @Test
  void totalDownloadsSumsAllAssets() {
    var json =
        """
        {
          "tag_name": "fp.build24",
          "assets": [
            {"name": "a.jar", "download_count": 12, "size": 100},
            {"name": "b.jar", "download_count": 30, "size": 200},
            {"name": "c.txt", "download_count": 5, "size": 10}
          ]
        }
        """;
    var release = gson.fromJson(json, Release.class);

    assertEquals(47, UpdateChecker.totalDownloads(release));
  }

  @Test
  void totalDownloadsIsZeroWithoutAssets() {
    var json = "{\"tag_name\": \"fp.build24\"}";
    var release = gson.fromJson(json, Release.class);

    assertEquals(0, UpdateChecker.totalDownloads(release));
  }

  @Test
  void totalDownloadsIsZeroWithEmptyAssets() {
    var release = new Release();
    release.setAssets(java.util.List.of());

    assertEquals(0, UpdateChecker.totalDownloads(release));
  }

  @Test
  void assetDeserializesDownloadCount() {
    var json =
        """
        {"name": "fakeplayer-fp.build24.jar", "download_count": 92, "size": 2773186,
         "browser_download_url": "https://example.com/x.jar"}
        """;
    var asset = gson.fromJson(json, Release.Asset.class);

    assertEquals(92, asset.getDownloadCount());
  }

  @Test
  void stripTagPrefixHandlesVAndPlain() {
    assertEquals("1.2.3", UpdateChecker.stripTagPrefix("v1.2.3"));
    assertEquals("1.2.3", UpdateChecker.stripTagPrefix("V1.2.3"));
    assertEquals("fp.build24", UpdateChecker.stripTagPrefix("fp.build24"));
    assertNull(UpdateChecker.stripTagPrefix(""));
    assertNull(UpdateChecker.stripTagPrefix(null));
  }
}
