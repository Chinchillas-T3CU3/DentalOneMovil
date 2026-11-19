# DentalOneMovil

Aplicación Android nativa en Kotlin para Dental One. Usa Android API 36 para compilar y admite dispositivos a partir de API 30.

## Inicio de sesión

Usa el correo y la contraseña de una cuenta verificada de Dental One. La app autentica con `POST /api/user/login` en la API de Dental One alojada en Render. El acceso a Citas y Pagos se habilita después de que el servidor devuelve una sesión válida.

- El cliente usa HTTPS con la validación de certificados de Android, sin tráfico HTTP ni redirecciones.
- La aplicación no escribe la contraseña ni el JWT en disco. La sesión local conserva únicamente el identificador de cuenta y el vencimiento en memoria. El vencimiento toma el tiempo restante informado por el servidor con un máximo de una hora.
- Cerrar sesión, vencer el plazo o perder el proceso exige ingresar otra vez. Cerrar sesión limpia la pila de navegación.
- Citas y Pagos siguen siendo módulos de demostración con datos locales. Las preferencias están separadas por cuenta. Los datos antiguos, que no tienen un propietario identificable, no se muestran dentro de una cuenta ni se eliminan.
- Deshabilitamos las copias de seguridad de la aplicación y excluimos las preferencias de la transferencia de dispositivo. Las pantallas de acceso y las pantallas protegidas bloquean capturas mediante Android.

El backend administra las cuentas y firma el JWT. Para un uso real con datos clínicos, faltaría conectar Citas y Pagos a la API y aplicar controles del lado del servidor, incluyendo limitación de intentos y autorización por recurso. Usa únicamente cuentas de prueba para verificar el flujo.

## Cómo probar

Con JDK 17 y Android SDK 36 instalados, abre este proyecto en Android Studio o ejecuta estos comandos desde su raíz en PowerShell.

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

En un emulador o un dispositivo con acceso a internet, verifica que la app arranque en el formulario, rechace datos incorrectos, abra Citas después de autenticar una cuenta válida y vuelva al formulario al cerrar sesión. Comprueba también que Atrás no abra la pantalla privada tras cerrar sesión y que una segunda cuenta no vea las citas locales de la primera.

## Repositorio Git

Estos cambios pertenecen a **DentalOneMovil**, que se distingue por su `settings.gradle.kts` y su módulo Android `app/`. En el clon móvil, la rama puede llamarse `feature/inicio-sesion`. Revisa y versiona `README.md`, los cambios en `app/src/main` y `app/src/test`, y las dos configuraciones de Gradle que habilitan JSON para las pruebas en JVM. Mantén fuera de Git las credenciales, las dependencias descargadas, `local.properties` y los archivos de compilación.

El ZIP original identifica el commit base `df5e2b1a0a6f525a38ce0c2b0dedd828376544b2`. Si recibiste el parche por separado, comprueba que aplique con `git apply --check` antes de aplicarlo en una rama del clon móvil.
