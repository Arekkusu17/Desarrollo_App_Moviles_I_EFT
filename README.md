# La Masa

[Repositorio del proyecto](https://github.com/Arekkusu17/Desarrollo_App_Moviles_I_EFT) · Versión 1.2

Aplicación Android para gestionar clientes, pedidos y repartos de una pizzería. Funciona sin conexión con Kotlin, Jetpack Compose y MVVM. Los datos permanecen en el dispositivo.

## Capturas

| Administración | Reparto | Aviso de proximidad | Entrega |
|:---:|:---:|:---:|:---:|
| ![Resumen de pedidos](evidencias_s9/v11-telefono-home.png) | ![Pedido en camino](evidencias_s9/v11-telefono-driver.png) | ![Aviso al cliente](evidencias_s9/v11-telefono-customer.png) | ![Entrega y promoción](evidencias_s9/v11-telefono-delivered.png) |

<details>
<summary>Inicio de sesión y vistas en tablet con tema oscuro</summary>

[Acceso en teléfono](evidencias_s9/v11-telefono-login.png) y [acceso en tablet](evidencias_s9/v11-tablet-login.png)

| Administración | Reparto |
|:---:|:---:|
| ![Administración en tablet](evidencias_s9/v11-tablet-home.png) | ![Repartidor en tablet](evidencias_s9/v11-tablet-driver.png) |
| ![Aviso de proximidad en tablet](evidencias_s9/v11-tablet-customer.png) | ![Entrega en tablet](evidencias_s9/v11-tablet-delivered.png) |

</details>

## Ejecución

Abre el proyecto en Android Studio con JDK 25 y Android SDK 37. Sincroniza Gradle y ejecuta `app` en Android 7.0 o superior. En **Pedidos**, habilita las notificaciones si Android solicita permiso.

## Cuentas de demostración

La contraseña inicial es `Pizza1234`. Para restablecerla, selecciona el perfil y pulsa **Olvidé mi contraseña**. Estas claves solo sirven para la simulación local.

| Perfil | Correo | Recuperación |
|---|---|---|
| Administración | admin@pizza.cl | `09c5e91ae4fd` |
| Cliente | cliente@pizza.cl | `8cca732c7817` |
| Repartidor A | repartidor@pizza.cl | `ab49353c0fa9` |
| Repartidor B | repartidor.b@pizza.cl | `23659c80d66a` |
| Repartidor C | repartidor.c@pizza.cl | `7e5bf8156305` |

Crea un pedido para `cliente@pizza.cl`, márcalo como listo y entra con el repartidor asignado. Pulsa **Iniciar reparto**. Si sigue en camino después de 30 segundos, el cliente recibe un aviso de proximidad simulado. Cambia de perfil en el mismo dispositivo para consultar el historial.

## Acceso al CSV

`PedidosProvider` exige el permiso `com.example.pizzeriaapp.eft.permission.READ_ORDERS` de nivel `signature` para el acceso directo. Al compartir, la app concede al destinatario acceso temporal de solo lectura a `/pedidos.csv`.

## Pruebas

Pasaron 4 pruebas unitarias y 13 instrumentadas en cada emulador (Medium Phone en vertical y Pixel Tablet en horizontal). Se verificaron los permisos del CSV, el inicio y cierre del reparto con `AvisosPedidoService`, las validaciones del formulario, el filtro por estado y las columnas del listado según el ancho disponible.

![Android Studio con las 13 pruebas aprobadas en Pixel Tablet](evidencias_s9/v12-android-studio.jpg)

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
./gradlew :app:connectedDebugAndroidTest
```

El segundo comando requiere un dispositivo o emulador conectado.
