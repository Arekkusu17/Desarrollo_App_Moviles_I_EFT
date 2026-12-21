package com.example.pizzeriaapp

import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.filters.SdkSuppress
import com.example.pizzeriaapp.persistencia.ContratosPedidos
import org.junit.Assert.*
import org.junit.Test

class PedidosProviderTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext

    @Test @SdkSuppress(minSdkVersion = 26)
    fun csvGrantIsReadOnlyAndRevocable() {
        val recipient = instrumentation.context
        val uri = ContratosPedidos.uri
        val read = Intent.FLAG_GRANT_READ_URI_PERMISSION
        val write = Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        fun permission(mode: Int) = app.checkUriPermission(uri, -1, recipient.applicationInfo.uid, mode)
        assertEquals(PackageManager.PERMISSION_DENIED, permission(read))
        try {
            app.grantUriPermission(recipient.packageName, uri, read)
            assertEquals(PackageManager.PERMISSION_GRANTED, permission(read))
            assertEquals(PackageManager.PERMISSION_DENIED, permission(write))
        } finally {
            app.revokeUriPermission(recipient.packageName, uri, read)
        }
        assertEquals(PackageManager.PERMISSION_DENIED, permission(read))
    }

    @Suppress("DEPRECATION")
    @Test fun csvProviderRequiresAppSignature() {
        val permission = app.packageName + ".permission.READ_ORDERS"
        val pm = app.packageManager
        val provider = requireNotNull(pm.resolveContentProvider(ContratosPedidos.autoridad, 0))
        assertTrue(provider.exported)
        assertTrue(provider.grantUriPermissions)
        assertEquals(permission, provider.readPermission)
        assertEquals(permission, provider.writePermission)
        assertEquals(PermissionInfo.PROTECTION_SIGNATURE,
            pm.getPermissionInfo(permission, 0).protectionLevel and PermissionInfo.PROTECTION_MASK_BASE)
    }
}
