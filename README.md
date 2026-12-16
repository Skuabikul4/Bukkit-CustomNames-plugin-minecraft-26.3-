# CustomNames

Plugin para PaperMC 26.3 (build 277+) que cambia el nombre que se ve **encima de los jugadores** (no toca el chat ni la tablist) y añade **degradados y colores** al texto.

## Comandos (permiso `customnames.admin`)

- `/nc edit <contenido>` — línea del nombre (por defecto `%Player_name%`)
- `/nc edit pre|post|up|down <contenido>` — antes, después, arriba o abajo (`none` para vaciar)
- `/nc preview <texto>` — previsualiza texto con placeholders y colores
- `/nc vars` — lista las variables disponibles
- `/nc info`, `/nc reset`, `/nc reload`

## Variables

Propias (no necesitan nada): `%Player_name%` `%Player_displayname%` `%Player_uuid%` `%Player_world%`
`%Player_gamemode%` `%Player_level%` `%Player_health%` `%Player_max_health%` `%Player_food%` `%Player_ping%`
`%Player_x%` `%Player_y%` `%Player_z%` `%Server_online%` `%Server_max_players%` `%Server_tps%`
`%Server_time%` `%Server_date%` `%Vault_prefix%` `%Vault_suffix%` (Vault opcional).

Si **PlaceholderAPI** está instalado, también funciona cualquiera de sus placeholders (instala la expansión
con `/papi ecloud download <Nombre>` y `/papi reload`).

## Colores y degradados

| Sintaxis | Resultado |
|---|---|
| `{C:RED}Hola {C:BLUE}Mundo!` | "Hola" en rojo, "Mundo!" en azul (`{C:RESET}` quita el color) |
| `{G:RED}Hola mundo!{G:BLUE}` | degradado rojo → azul (el primer tag abre, el segundo cierra) |
| `{RGB-G:0,255,0}hola{RGB-G:255,0,0}` | degradado RGB (también `RBG-G`); acepta `r,g,b` o `#rrggbb` |
| `&a` `&l` `&#ff8800` | códigos clásicos (se pueden desactivar en config) |

Funciona en: el nombre sobre la cabeza, chat, carteles, yunque (renombrar) y libros firmados.
Permiso para jugadores: `customnames.format` (por defecto true). Cada sitio se activa/desactiva en `config.yml`.

## Compilar en GitHub

Sube el proyecto a un repositorio. El workflow `.github/workflows/build.yml` compila con JDK 25 en cada push:
descarga el jar desde **Actions → (última ejecución) → Artifacts → CustomNames**.

Para publicarlo como Release, crea un tag: `git tag v1.0.0 && git push origin v1.0.0`.

## Compilar en local

Requiere JDK 25: `mvn package` → `target/CustomNames-1.0.0.jar`.
