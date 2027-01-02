package io.github.endlesspixel.fakeplayer.core.aichat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

class MarkdownRendererTest {

  private static String plain(String markdown) {
    return MarkdownRenderer.toPlainText(markdown);
  }

  private static String rendered(String markdown) {
    return PlainTextComponentSerializer.plainText()
        .serialize(MarkdownRenderer.toComponent(markdown));
  }

  @Test
  void stripsHeadingMarks() {
    assertEquals("FakePlayer-CE.Build24", plain("# FakePlayer-CE.Build24"));
    assertEquals("Some section", plain("### Some section"));
  }

  @Test
  void keepsBoldTextButDropsMarks() {
    assertEquals("this is important", plain("**this is important**"));
    assertEquals("a * b", plain("a * b"));
  }

  @Test
  void turnsBulletsIntoDots() {
    var out = plain("- first item - second item");
    assertTrue(out.contains("• first item"), out);
    assertFalse(out.contains("- first"), out);
  }

  @Test
  void stripsCodeFencesButKeepsContent() {
    var out = plain("before ```fp build24``` after");
    assertTrue(out.contains("fp build24"), out);
    assertFalse(out.contains("```"), out);
  }

  @Test
  void linkKeepsLabelAndUrlInPlainMode() {
    var out = plain("see [the site](https://example.com) now");
    assertTrue(out.contains("the site"), out);
    assertTrue(out.contains("https://example.com"), out);
    assertFalse(out.contains("]("), out);
  }

  @Test
  void flattensMultipleLinesIntoOne() {
    var out = plain("line one\nline two\nline three");
    assertEquals("line one line two line three", out);
  }

  @Test
  void componentAndPlainProduceSameVisibleText() {
    var md = "## Build 24\n- **Faster** spawning\n- Fixes `userCache` writes";
    assertEquals(plain(md), rendered(md));
  }

  @Test
  void stripsHorizontalRules() {
    assertEquals("", plain("---"));
    assertEquals("", plain("***"));
  }

  @Test
  void multilineComponentPreservesLineBreaks() {
    var md = "## Build 24\n- **Faster** spawning\n- Fixes `userCache` writes";
    var out =
        PlainTextComponentSerializer.plainText()
            .serialize(MarkdownRenderer.toMultilineComponent(md));
    assertEquals("Build 24\n• Faster spawning\n• Fixes userCache writes", out);
  }

  @Test
  void multilineComponentSkipsBlankLinesAndRulesWithoutExtraGaps() {
    var md = "line one\n\n---\nline two\r\n   \n***\nline three";
    var out =
        PlainTextComponentSerializer.plainText()
            .serialize(MarkdownRenderer.toMultilineComponent(md));
    assertEquals("line one\nline two\nline three", out);
  }
}
