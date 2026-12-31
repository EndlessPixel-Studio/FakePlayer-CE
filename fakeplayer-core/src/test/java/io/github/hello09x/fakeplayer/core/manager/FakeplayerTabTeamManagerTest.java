package io.github.hello09x.fakeplayer.core.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class FakeplayerTabTeamManagerTest {

  @Test
  void longGroupNamesKeepDistinctTeamNamesWithinScoreboardLimit() {
    var groups =
        List.of(
            "administrator",
            "administration",
            "administrators",
            "moderator",
            "moderators",
            "moderator_helper",
            "super_administrator");
    var names = new HashSet<String>();
    for (var group : groups) {
      var team = FakeplayerTabTeamManager.teamName(12, group);
      assertTrue(team.length() <= 16, team);
      assertTrue(team.startsWith("fp012_"), team);
      assertTrue(names.add(team), "duplicate team name for " + group + ": " + team);
      assertEquals(team, FakeplayerTabTeamManager.teamName(12, group));
    }
    assertNotEquals(
        FakeplayerTabTeamManager.teamName(12, "administrator"),
        FakeplayerTabTeamManager.teamName(12, "administration"));
    assertNotEquals(
        FakeplayerTabTeamManager.teamName(12, "administrator"),
        FakeplayerTabTeamManager.teamName(13, "administrator"));
  }

  @Test
  void shortGroupNamesStayUnchanged() {
    assertEquals("fp001_vip", FakeplayerTabTeamManager.teamName(1, "vip"));
    assertEquals("fp000_default", FakeplayerTabTeamManager.teamName(0, "default"));
  }
}
