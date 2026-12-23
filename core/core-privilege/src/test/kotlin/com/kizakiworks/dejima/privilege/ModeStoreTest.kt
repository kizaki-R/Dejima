package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.api.WorkingMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ModeStoreTest {
    @Test fun earlierModesBecomeOneOfTheTwo() {
        assertEquals(WorkingMode.BASIC, ModeStore.read(null, true))
        assertEquals(WorkingMode.BASIC, ModeStore.read("SHIZUKU", true))
        assertEquals(WorkingMode.FULL, ModeStore.read("ROOT", true))
        assertEquals(WorkingMode.FULL, ModeStore.read("FULL", true))
        assertEquals(WorkingMode.BASIC, ModeStore.read("NONE", true))
    }

    @Test fun aSecondUserCanOnlyLook() = assertEquals(WorkingMode.NONE, ModeStore.read("FULL", false))
}
