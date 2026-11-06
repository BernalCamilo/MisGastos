package com.misgastos

import com.misgastos.data.Person
import com.misgastos.data.personKey
import com.misgastos.ui.sameName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeopleTest {
    @Test fun sameNameIgnoresCaseAccentsAndSpaces() {
        assertEquals(personKey("Julián"), personKey("julian"))
        assertEquals(personKey("  JULIAN  "), personKey("Julián"))
        assertEquals(personKey("María  José"), personKey("maria jose"))
        assertNotEquals(personKey("Juli"), personKey("Julián"))
    }

    @Test fun findsDuplicateExceptItself() {
        val people = listOf(Person(1, "Julián"), Person(2, "Andrés"))
        assertEquals(1L, people.sameName("julian")?.id)
        assertNull(people.sameName("Julián", except = 1))
        assertNull(people.sameName("Camilo"))
    }
}
