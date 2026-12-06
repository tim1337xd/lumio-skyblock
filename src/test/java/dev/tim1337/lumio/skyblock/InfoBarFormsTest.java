package dev.tim1337.lumio.skyblock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** The shorter forms of the info bar's SkyBlock texts; dates and times as the sidebar recordings have them. */
class InfoBarFormsTest {
	@Test
	void theDateLosesItsFirstWordThenAllButTheTime() {
		assertEquals("Summer 31st, 12:50pm", InfoBarForms.shorterDate("Late Summer 31st, 12:50pm"));
		assertEquals("Autumn 31st, 12:50pm", InfoBarForms.shorterDate("Early Autumn 31st, 12:50pm"));
		assertEquals("2:20pm", InfoBarForms.shorterDate("Spring 24th, 2:20pm"));
		assertNull(InfoBarForms.shorterDate("2:20pm"));
	}

	@Test
	void aDateWithoutATimeKeepsItsDay() {
		assertEquals("Winter 5th", InfoBarForms.shorterDate("Late Winter 5th"));
		assertNull(InfoBarForms.shorterDate("Winter 5th"));
	}

	@Test
	void amountsAreShort() {
		assertEquals("1.18M", InfoBarForms.shorterAmount("1,183,675"));
		assertEquals("7.2k", InfoBarForms.shorterAmount("7,247"));
		assertNull(InfoBarForms.shorterAmount("998"));
		assertNull(InfoBarForms.shorterAmount("12.5k"), "short already, as the server sends it");
		assertNull(InfoBarForms.shorterAmount(""));
		assertNull(InfoBarForms.shorterAmount("9".repeat(40)));
	}
}
