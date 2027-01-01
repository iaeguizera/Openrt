package app.openrt.nativeapp

import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantEvalsTest {
    @Test fun evals() {
        assertEquals(emptyList<String>(), EvalRunner.run(false))
    }
}
