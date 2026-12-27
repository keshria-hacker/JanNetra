package app.jannetra

import app.jannetra.ui.ReportStage
import app.jannetra.ui.storyError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReportStepsTest {
    @Test fun firstMissingChoiceIsExplained() {
        assertEquals(R.string.missing_topic, storyError(" ", "", ""))
        assertEquals(R.string.missing_time, storyError("Other", " ", ""))
        assertEquals(R.string.err_short, storyError("Other", "Today", ""))
    }

    @Test fun onlyTheTrimmedDescriptionCounts() {
        assertEquals(R.string.err_short, storyError("Other", "Today", " ${"x".repeat(19)} "))
        assertNull(storyError("Other", "Today", "x".repeat(20)))
        assertNull(storyError("Other", "Today", "x".repeat(500)))
        assertEquals(R.string.err_short, storyError("Other", "Today", "x".repeat(501)))
    }

    @Test fun supportsUnicodeAndAdditionalServerChoices() {
        assertNull(storyError("Public works", "Not sure", "यह जाँच के लिए एक काल्पनिक रिपोर्ट है।"))
    }

    @Test fun backMovesOneStepWithoutWrapping() {
        assertEquals(ReportStage.Details, ReportStage.Review.previous())
        assertEquals(ReportStage.Story, ReportStage.Details.previous())
        assertEquals(ReportStage.Story, ReportStage.Story.previous())
    }
}
