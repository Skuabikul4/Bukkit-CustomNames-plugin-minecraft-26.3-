# CustomNames

Plugin para PaperMC 26.3 (build 277+) que cambia el nombre que se ve **encima de los jugadores** (no toca el chat ni la tablist).

## Comandos (permiso `customnames.admin`)

- `/nc edit <contenido>` — línea del nombre (por defecto `%Player_name%`)
- `/nc edit pre|post|up|down <contenido>` — antes, después, arriba o abajo (`none` para vaciar)
- `/nc info`, `/nc reset`, `/nc reload`

Placeholders: `%Vault_prefix%`, `%Player_name%`, `%Vault_suffix%` (Vault es opcional).
Colores: `&a`, `&#rrggbb`. Salto de línea: `\n`.

## Compilar en GitHub

Sube el proyecto a un repositorio. El workflow `.github/workflows/build.yml` compila con JDK 25 en cada push:
descarga el jar desde **Actions → (última ejecución) → Artifacts → CustomNames**.

Para publicarlo como Release, crea un tag: `git tag v1.0.0 && git push origin v1.0.0`.

## Compilar en local

Requiere JDK 25: `mvn package` → `target/CustomNames-1.0.0.jar`.
