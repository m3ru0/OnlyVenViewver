# OnlyHaven Viewer

Visor nativo para Android (Kotlin + Jetpack Compose + Material 3) conectado a la API de OnlyHaven (`https://cum.st`).

## Qué incluye
- **Explorar creadores** con paginación real en servidor (`o`, `n=50`, `total`), búsqueda y todos los filtros de la extensión de referencia (`service`, `gender`, `sort`, `content`, `tag`).
- **Perfil de creador** con banner (`header.webp`), avatar (`avatar.webp`), estadísticas, etiquetas de comunidad, filtro local de posts y paginación.
- **Visor de publicaciones** con modo vertical continuo y modo horizontal paginado, visor de imágenes en pantalla completa con zoom y guardado en galería (`MediaStore`).
- **Soporte de video (Media3 / ExoPlayer)** inline y en pantalla completa con rotación.
- **Favoritos e historial locales** guardados en Room, con exportación e importación JSON.
- **WebView integrado** con cookies compartidas (`WebViewCookieJar`) y detección de enlaces `/creators/...` para abrirlos en el visor nativo.
- **Compilación automática en GitHub Actions** (`Build APK`) sin necesidad de secrets ni keystore externo.

## Notas importantes
- `OnlyHaven.kt` / `Dto.kt` de referencia solo modelan adjuntos `image` y `gif`; el soporte para videos (`kind == "video"` o `mimeType` `video/*`) está añadido de forma defensiva y conviene confirmarlo con un JSON real de un post con video si alguno no aparece.
- La extensión de referencia no expone búsqueda global de posts ni endpoints de favoritos de cuenta; ambos funcionan en local (Room).
- El dominio base es editable desde **Ajustes** (`https://cum.st` por defecto).
- `applicationId`: `io.onlyhavenviewer.app` (convive instalada junto a `PawchivePrev` sin sobrescribirla).

## Cómo compilar en GitHub
1. Sube todo el contenido de esta carpeta a la raíz de tu repositorio nuevo en GitHub.
2. Ve a la pestaña **Actions** → **Build APK**.
3. Descarga el artefacto `OnlyHavenViewer-APK` cuando termine en verde.
