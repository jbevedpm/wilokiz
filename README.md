# Wilokiz

Mascota virtual para Android, en pixel art, que vive en un widget de tu pantalla de inicio. La
cuidás desde ahí mismo, crece con vos y aprende trucos. No tiene publicidad, no pide cuentas y no
usa internet.

<img src="docs/widget.gif" width="525" alt="El widget: un perro que saluda, con botones para darle de comer, jugar, bañarlo, pasear y dormir">

<img src="docs/mascota.png" width="200" alt="Pantalla principal"> <img src="docs/trucos.png" width="200" alt="Trucos"> <img src="docs/casa.png" width="200" alt="Casa decorada"> <img src="docs/album.png" width="200" alt="Álbum de fotos">

- Perros de 12 razas, gatos de 6, pez, carpincho, pony y Nubarrón, una tormenta chiquita
- Nace chiquita, crece y forma su carácter según cómo la críes
- Cuatro trucos por animal, que después hace sola en el widget
- Paseos con hallazgos, que sirven para decorar la casa
- Álbum de fotos con sus momentos importantes
- Pantalla gris opcional, como las de antes

Nunca se muere: si la descuidás se pone triste y se enferma, pero con el remedio se recupera.

Necesita Android 8 o posterior.

## Instalar

1. Desde el teléfono, **[descargá Wilokiz 0.3.1](https://github.com/jbevedpm/wilokiz/raw/main/descargas/Wilokiz.apk)**.
2. Abrilo. La primera vez, Android te pide permitir que el navegador (o la app de archivos)
   instale aplicaciones. Aceptá y volvé atrás.
3. Tocá **Instalar**.

Descargala solo desde esta página. Cuando termines, conviene volver a quitarle ese permiso al
navegador, desde los ajustes de Android.

Para actualizar, instalá la versión nueva encima. Tu mascota se conserva.

### Si el teléfono no te deja instalarla

Es normal: Android desconfía de las apps que no vienen de una tienda. Según el teléfono, puede
frenarla una de estas dos protecciones. **Apagala solo para instalar Wilokiz y volvé a prenderla
apenas termines.** La app sigue funcionando igual.

**Samsung: Bloqueador automático.** Viene activado en los modelos más nuevos y no deja instalar
apps de afuera de las tiendas.

1. Entrá a **Ajustes > Seguridad y privacidad > Bloqueador automático** y apagalo.
2. Instalá Wilokiz.
3. Volvé al mismo lugar y **prendelo de nuevo**.

Más información en [la página de Samsung](https://www.samsung.com/latin/support/mobile-devices/protege-tu-dispositivo-galaxy-con-la-nueva-funcion-de-bloqueo-automatico/).

**Google Play Protect.** Puede avisarte que no conoce la app u ofrecerte analizarla. Dejá que la
analice. Si aun así no te deja seguir:

1. Abrí **Play Store**, tocá tu foto de perfil y entrá a **Play Protect > Configuración**.
2. Apagá **Analizar las apps con Play Protect**. Si te ofrece pausarlo en lugar de apagarlo,
   elegí pausarlo.
3. Instalá Wilokiz.
4. Volvé al mismo lugar y **prendelo de nuevo**.

Más información en [la ayuda de Google](https://support.google.com/googleplay/answer/2812853?hl=es-419).

Los nombres de los menús pueden cambiar un poco según el teléfono.

## Primeros pasos

1. Elegí el animal, la raza y el color, y ponele un nombre.
2. En el menú, entrá a **Poner el widget en la pantalla** y elegí el grande o el chico. Si tu
   teléfono no lo agrega solo, mantené apretada la pantalla de inicio y buscá **Widgets**.
3. Fijate en la barrita de cada botón: si se pone roja, hace falta.

Para hacerle mimos, tocala. De noche duerme, de 22 a 8.

## Cómo crece

- **Edades:** a los 3 días es joven y a los 10 ya es grande, más o menos. Si la pasa mal crece más
  despacio, pero nunca vuelve atrás.
- **Carácter:** puede salir pura travesura, puro mimo o pura calma.
- **Trucos:** cada uno se aprende practicando 5 veces. El tercero pide que sea joven y el cuarto,
  que sea grande.
- **Hallazgos:** aparecen en los paseos. El gato y el pez, que no salen, los encuentran jugando.

Podés tener varias mascotas. La que no está en casa queda de vacaciones y no necesita nada.

## Compilar

Hace falta JDK 17 o posterior, Gradle 8.9 o posterior y el SDK 34 de Android. Abrí la carpeta en
Android Studio, o ejecutá:

```
gradle assembleDebug
gradle testDebugUnitTest
```

Con `SHOTS=/una/carpeta`, las pruebas dejan ahí capturas de todas las pantallas. Para firmar la
versión final, `WILOKIZ_KEYSTORE` tiene que apuntar a la clave, que no está en este repositorio.

Está escrita en Kotlin, sin bibliotecas externas. El código está en
`app/src/main/java/app/mascota/widget`:

| Archivo | Qué hace |
| --- | --- |
| `Pet.kt` | La vida de la mascota, calculada según el tiempo que pasó |
| `Growing.kt` | Edades, carácter, trucos, hallazgos, adornos y álbum |
| `Home.kt` | Guarda las mascotas |
| `Widgets.kt` | Los widgets, sus botones y la alarma que los actualiza sin despertar el teléfono |
| `Scene.kt`, `Art.kt` | Dibujan la escena, para la app y el widget |
| `MainActivity.kt`, `MoreActivity.kt`, `AdoptActivity.kt`, `SceneView.kt`, `CareButton.kt` | Las pantallas |
| `Sounds.kt`, `Reminders.kt` | Sonidos y avisos (los avisos vienen apagados) |
| `tools/arte.py` | Genera todos los dibujos (Pillow y NumPy) |

## Créditos

Tipografía [Jersey 10](https://fonts.google.com/specimen/Jersey+10), con
[licencia OFL](app/src/main/assets/Jersey10-OFL.txt). Los dibujos y los sonidos son originales.
