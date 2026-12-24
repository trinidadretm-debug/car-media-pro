# Car Media Pro

Reproductor multimedia para radios de coche con Android: radio en vivo, TV, música y video en una sola pantalla horizontal, pensada para usarse con botones grandes y con los mandos del volante.

![Pantalla principal](capturas/todo.png)

## Qué hace

- **Radio:** unas 390 emisoras incluidas, sobre todo dominicanas, con buscador, categorías y favoritos. Si la emisora se corta, la app vuelve a conectar sola.
- **TV:** más de 7.000 canales por país, con guía de programación cuando existe, favoritos y límite de 720p para gastar menos datos.
- **Música y video:** archivos de la memoria o del USB, con carátulas, colas, repetición y modo aleatorio.
- **Sonido:** ecualizador, ganancia de salida ajustable y visualizador que sigue el audio real.
- **Coche:** teclas del volante, reproducción en segundo plano y navegación desde Android Auto.
- **Listas propias:** importa listas M3U o M3U8 desde una dirección o un archivo.

| Radio | TV |
| --- | --- |
| ![Radio](capturas/radio.png) | ![TV](capturas/tv.png) |

| Opciones y versión | Videos |
| --- | --- |
| ![Opciones](capturas/opciones.png) | ![Videos](capturas/videos.png) |

## Instalar

Descarga el APK desde la sección **Releases** del repositorio y ábrelo en el equipo. Necesita Android 8.0 o superior.

## Compilar

Necesitas Android Studio (incluye el JDK) y el SDK de Android 36. Desde PowerShell, en la carpeta del proyecto:

```powershell
.\actualizar.ps1
```

El script sube la versión, compila y deja el APK en `Car Media Pro.apk`. Opciones:

| Comando | Versión |
| --- | --- |
| `.\actualizar.ps1` | 1.0.0 → 1.0.1, correcciones |
| `.\actualizar.ps1 -Tipo menor` | 1.0.1 → 1.1.0, funciones nuevas |
| `.\actualizar.ps1 -Tipo mayor` | 1.1.0 → 2.0.0, cambios grandes |
| `.\actualizar.ps1 -Tipo ninguno` | sin cambio |

La versión se guarda en `version.properties` y se ve en la app, en el botón **Más**.

## Organización del código

```text
app/src/main/java/com/carmedia/pro/
├── core/           reproducción, guía de TV, lectura de listas M3U, teclas del volante
├── data/           base de datos Room y modelos
└── presentation/   pantallas en Jetpack Compose
app/src/main/assets/   listas de radio y TV incluidas
scripts_tv/            herramientas para comprobar y actualizar la lista de TV
```

## Sobre los canales

La app no aloja contenido. Las listas enlazan a direcciones de terceros, la mayoría recogidas por [iptv-org](https://github.com/iptv-org/iptv), que pueden cambiar o dejar de funcionar en cualquier momento. Los derechos de cada señal pertenecen a sus titulares.
