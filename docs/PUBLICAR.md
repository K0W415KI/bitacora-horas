# Antes de publicar en Google Play

Lo hace el dueño: abrir la cuenta, aceptar términos y publicar. Los requisitos cambian; hay que confirmarlos en la consola de Google Play al momento de subirla.

1. **Confirmar el identificador** `bitacora.horas` (en `app/build.gradle.kts`). No se puede cambiar después.
2. **Clave de firma propia.** La del repo (`prueba/prueba.keystore`) es solo para pruebas y no sirve para publicar. Crear otra, fuera del repo, y guardar dos copias fuera de línea:
   `keytool -genkeypair -v -keystore bitacora.keystore -alias bitacora -keyalg RSA -keysize 4096 -validity 10000`
   Una app firmada con otra clave no se instala encima de la de pruebas: hay que desinstalarla y volver a vincular.
3. **Política de privacidad:** [PRIVACIDAD.md](PRIVACIDAD.md), revisada por un abogado, con nombre y contacto, y publicada en una dirección web.
4. **Seguridad de los datos:** la app no recolecta para quien la publica. Lo que pasa por el buzón va cifrado de punta a punta; la dirección de internet, la hora y el tamaño que ven esos servidores hay que resolverlos al llenar el formulario.
5. **Servicio en primer plano** (`connectedDevice`): justificarlo y mostrarlo en un video. Es el aviso «Estás trabajando», que empieza cuando la persona toca «Llegué» y termina con «Me voy».
6. **Ubicación en segundo plano:** la app la declara solo hasta Android 11, porque ahí la exige el Bluetooth. Google puede pedir una explicación. Si complica la aprobación, la alternativa es quitarla y que en esos teléfonos el Bluetooth funcione solo con la app abierta.
7. **Apps que controlan empleados:** confirmar si hay que declararla. Es una bitácora que lleva quien trabaja, con un aviso siempre visible y sin ubicación.
8. **Datos oficiales:** la ficha tiene que citar a ARCA como fuente y aclarar que la app no pertenece al Estado.
9. **Prueba previa:** una cuenta personal nueva necesitaba, según el plan, 12 personas probando 14 días seguidos.
