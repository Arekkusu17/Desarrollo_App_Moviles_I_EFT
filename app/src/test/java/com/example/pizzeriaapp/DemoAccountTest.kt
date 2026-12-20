package com.example.pizzeriaapp

import org.junit.Assert.*
import org.junit.Test

class DemoAccountTest {
    @Test fun accountsAndOrdersAreScoped() {
        assertNull(DemoAccount.find("invalid"))
        assertEquals(DemoAccount.ADMIN, DemoAccount.find(" ADMIN@pizza.cl "))
        assertTrue(DemoAccount.ADMIN.canView("otra@pizza.cl", null))
        assertTrue(DemoAccount.CUSTOMER.canView("Cliente@pizza.cl", null))
        assertFalse(DemoAccount.CUSTOMER.canView("otra@pizza.cl", "Repartidor A"))
        assertTrue(DemoAccount.DRIVER.canView("", "Repartidor A"))
        assertFalse(DemoAccount.DRIVER.canView("", "Repartidor B"))
        assertFalse(DemoAccount.DRIVER.canView("", null))
    }

    @Test fun driversHaveSeparateAccess() {
        assertTrue(DemoAccount.DRIVER_B.canView("", "Repartidor B"))
        assertFalse(DemoAccount.DRIVER_B.canView("", "Repartidor C"))
        assertTrue(DemoAccount.DRIVER_C.canView("", "Repartidor C"))
        assertFalse(DemoAccount.DRIVER_C.canView("", "Repartidor A"))
        assertEquals(5, DemoAccount.entries.map { it.recoveryHash }.distinct().size)
    }

    @Test fun resetReplacesInitialPassword() {
        assertTrue(DemoPassword.matches("Pizza1234", null))
        assertFalse(DemoPassword.matches("incorrecta", null))
        val record = DemoPassword.encode("NuevaClave")
        assertTrue(DemoPassword.matches("NuevaClave", record))
        assertFalse(DemoPassword.matches("Pizza1234", record))
        assertFalse(DemoPassword.matches("NuevaClave", "invalid"))
    }
}
