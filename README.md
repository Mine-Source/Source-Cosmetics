# Source Cosmetics — La guía completa

**Tienda de cosméticos de chat para servidores de Minecraft, por Mine Source.**
Versión 1.0 · Para **Paper 1.21.11 (mínimo)** · Java 21 · Funciona en servidores premium y no premium (cracked) · **Compatible con cualquier plugin de chat.**

Esta guía está escrita para personas que **nunca han configurado un plugin**. No necesitas saber programar.

---
## Índice

1. [¿Qué es y qué hace?](#1-qué-es-y-qué-hace)
2. [Instalación en 3 minutos](#2-instalación-en-3-minutos)
3. [Tu primer día](#3-tu-primer-día)
4. [Cómo se lleva con tu plugin de chat](#4-cómo-se-lleva-con-tu-plugin-de-chat)
5. [Los 10 tipos de cosméticos](#5-los-10-tipos-de-cosméticos)
6. [Crear cosméticos (rápido, a mano o por archivos)](#6-crear-cosméticos)
7. [Monedas: con qué pagan los jugadores](#7-monedas)
8. [El diseño de la tienda (menus.yml)](#8-el-diseño-de-la-tienda)
9. [Integración: `integration:` en config.yml](#9-integración)
10. [PlaceholderAPI](#10-placeholderapi)
11. [Comandos y permisos](#11-comandos-y-permisos)
12. [Venir de Source Chat 3.x (importar compras)](#12-venir-de-source-chat-3x)
13. [Autocomprobación `/scosmetics check`](#13-autocomprobación)
14. [Solución de problemas](#14-solución-de-problemas)
15. [Para programadores: el contrato de metadatos](#15-para-programadores)
16. [Límites conocidos y glosario](#16-límites-conocidos-y-glosario)

---

## 1. ¿Qué es y qué hace?

Los jugadores gastan monedas en una **tienda** (`/cosmetics`) para personalizar su apariencia. El catálogo de una instalación nueva incluye 1.129 cosméticos de inicio: 1.000 adicionales de tags decorativos, colores de nombre/chat, mensajes y títulos, más el paquete base de 129. Las partículas y estelas también se incluyen en el paquete base; los prefijos siguen siendo definidos por los rangos reales del servidor:

| Tipo | Qué cambia |
|---|---|
| **Rango / prefijo** | El nombre real del rango del servidor (MEMBER, ADMIN, etc.) con el diseño visual elegido; no se inventan rangos de fantasía |
| **Tag** | Etiqueta junto a tu nombre |
| **Color de nombre** | Tu nombre con color o degradado |
| **Color de chat** | Tus mensajes con color o degradado |
| **Mensaje de entrada** | Lo que ve todo el servidor cuando entras |
| **Mensaje de salida** | Lo que ven cuando sales |
| **Título de entrada** | Un título grande en pantalla al entrar |

SourceCosmetics **no es un plugin de chat**: es la tienda. Se entiende con tu plugin de chat (el que sea) y le entrega los cosméticos para que él los muestre. Así puedes cambiar de plugin de chat sin perder la tienda ni las compras.

---

## 2. Instalación en 3 minutos

1. Descarga `SourceCosmetics-1.0.0.jar` y ponlo en la carpeta `plugins/` del servidor.
2. (Recomendado) Instala **PlaceholderAPI**: así cualquier plugin de chat puede usar los cosméticos.
3. (Opcional) Instala **Vault** y un plugin de economía si quieres cobrar con el dinero de tu servidor.
4. Reinicia el servidor. Se crea la carpeta `plugins/SourceCosmetics/` con todo lo necesario y unos cosméticos de ejemplo.
5. Escribe en el juego `/scosmetics check`: te dice, en verde/amarillo/rojo, si todo está bien y cómo arreglar lo que no.

> Si usas **Source Chat** (el otro plugin de Mine Source), no tienes que hacer nada más: se reconocen solos. La integración es opcional y se realiza mediante metadatos del jugador; ninguno de los dos plugins necesita al otro para arrancar. Puedes instalar, actualizar o quitar cualquiera de ellos sin crear una dependencia obligatoria.

---

## 3. Tu primer día

1. Hazte operador o dale el permiso `sourcecosmetics.admin` a tu cuenta.
2. Escribe `/cosmetics` y mira la tienda.
3. Escribe `/scosmetics check` y arregla lo que salga en rojo.
4. Decide la **moneda** (sección 7). Si no tienes economía, usa `currency.type: internal` y reparte monedas con `/scosmetics coins give <jugador> 500`.
5. Crea tus propios cosméticos: `/scosmetics quick tag Rey, Reina, VIP` (sección 6).
6. Prueba un cosmético sin comprarlo: `/scosmetics test <jugador> tag rey`.

---

## 4. Cómo se lleva con tu plugin de chat

SourceCosmetics **publica** lo que cada jugador lleva puesto de tres formas a la vez. Tu plugin de chat usa la que prefiera:

| Si usas… | Qué pasa |
|---|---|
| **Source Chat** | Todo automático: él muestra prefijos, tags, colores, mensajes de entrada/salida y tab. No tocas nada. Ambos plugins se cargan de forma independiente; si Source Chat no está instalado, SourceCosmetics sigue funcionando con sus propias opciones. |
| **Otro plugin de chat con PlaceholderAPI** | En su formato de chat escribe `%sourcecosmetics_prefix%` y `%sourcecosmetics_tag%` (ver sección 10). Casi todos los plugins de chat aceptan placeholders de PlaceholderAPI; mira la guía del tuyo para saber dónde se escriben. |
| **Ningún plugin de chat** | Activa `integration.chat-format: on` en `config.yml` y SourceCosmetics pone prefijo y tag en el chat por sí mismo. El color de nombre, tab y mensajes de entrada/salida ya los aplica solo. |

Nota: el **color de chat** (el de los mensajes) se aplica solo cuando SourceCosmetics se encarga del chat (modo `auto` sin Source Chat). Con otros plugins de chat puedes usar `%sourcecosmetics_chatcolor%` delante de `%message%` si tu plugin lo permite.

Además, al equipar algo SourceCosmetics puede **avisar a otros plugins** ejecutando comandos de consola (por ejemplo para refrescar el tab): `integration.on-change-commands` (sección 9).

---

## 5. Los 10 tipos de cosméticos

Cada tipo tiene su archivo en `plugins/SourceCosmetics/cosmetics/`:

`prefix.yml` · `tag.yml` · `namecolor.yml` · `chatcolor.yml` · `joinmsg.yml` · `quitmsg.yml` · `jointitle.yml` · `particle.yml` · `arrowtrail.yml` · `glow.yml`

Cada cosmético se ve así:

```yaml
items:
  dragon:                       # id (sin espacios, en minúsculas)
    name: Dragón                # nombre que ve el jugador en la tienda
    value: "<gradient:#f43f5e:#f59e0b><bold>[Dragón]</bold></gradient>"   # cómo se ve de verdad (MiniMessage)
    price: 800                  # 0 = gratis para todos
    icon: NAME_TAG              # material del icono
    rarity: epic                # common · rare · epic · legendary
    permission: ""              # opcional: solo quien tenga este permiso puede verlo/usarlo
    enabled: true               # false = oculto sin borrarlo
```

- Los mensajes de entrada/salida usan `<player>` para el nombre: `value: "<gold>¡Ha llegado <player>!"`.
- Los títulos tienen además `subtitle:`.
- En `value` solo se permiten **colores, negrita/cursiva…, degradados y arcoíris** (un cosmético nunca puede ejecutar comandos ni abrir enlaces). Si te equivocas, `/scosmetics check` te dice cuál está mal.

Después de editar un archivo escribe `/scosmetics reload`.

---

## 6. Crear cosméticos

### 6.1 Configuración rápida (recomendada)

Escribe nombres separados por comas y el plugin crea todo: colores, degradados, adornos, rareza y precio.

```
/scosmetics quick tag Rey, Reina, VIP
/scosmetics quick prefix Dragón | 800 | red > gold | epic, Fénix
/scosmetics quick namecolor Fuego | 900 | red > gold
/scosmetics quick joinmsg ¡Llegó <player>! // Bienvenido <player>
/scosmetics quick jointitle Hola ; <player>
```

Sin lista (`/scosmetics quick tag`) el plugin te **pide la lista en el chat**; escribe `cancelar` para salir.

**Formato de cada línea** (todo opcional salvo el nombre): `Nombre | precio | colores | rareza`
- Colores: `red`, `rojo`, `#ff0000`, un degradado `red > gold` o `rainbow`.
- Rareza: `common`, `rare`, `epic`, `legendary` (si no la pones se elige sola y el precio sube con la rareza).
- Mensajes: separa con `//`. Títulos: `Título ; Subtítulo`.

### 6.2 Por archivos

Crea un archivo en `plugins/SourceCosmetics/quick/` con el **tipo como nombre** (`tag.txt`, `prefix.txt`, `namecolor.txt`…) y **un nombre por línea**. En 30 segundos (o con `/scosmetics quick scan`) se convierte en cosméticos y el archivo se mueve a `quick/procesado/`.

### 6.3 A mano, por comando

```
/scosmetics add tag estrella 300 <gold>[★]
```
`/scosmetics add <tipo> <id> <precio> <formato>`. También: `price`, `toggle`, `remove`, `list` (sección 11).

### 6.4 Ajustes del modo rápido (`quick:` en config.yml)

`base-price` (precio común; rare ×2, epic ×4, legendary ×8), `small-caps` (tags en ꜱᴍᴀʟʟ ᴄᴀᴘꜱ) y `auto-scan-seconds`.

---

## 7. Monedas

`currency.type` en `config.yml`:

| Valor | Significa |
|---|---|
| `auto` | **Vault** si hay una economía registrada; si no, las **monedas internas de SourceCosmetics**. No depende de SourceChat. El proveedor Vault se vuelve a consultar cuando cambia el servicio económico. |
| `vault` | El dinero de tu plugin de economía (EssentialsX, CMI…). Necesita Vault. |
| `internal` | Monedas propias: `/scosmetics coins give <jugador> <cantidad>` (también `take`, `set`, `balance`). |
| `command` | **Cualquier otro plugin** de monedas o puntos: saldo por placeholder y cobro por comando. |

### Usar otro plugin de monedas (`type: command`)

Necesitas dos datos de ese plugin: un **placeholder que muestre el saldo** y un **comando de consola que reste**:

```yaml
currency:
  type: command
  command:
    balance-placeholder: "%tuplugin_saldo%"
    withdraw: "tucomando take %player% %amount%"
```

`%player%` y `%amount%` se reemplazan solos. **Protección:** después de cobrar, el plugin comprueba que el saldo bajó de verdad; si no bajó, no entrega el cosmético y avisa en consola (así un comando mal escrito nunca regala cosas).

Si quieres conectar un sistema de puntos externo (incluidas las monedas de una instalación antigua de Source Chat), configúralo explícitamente con `type: command`, su placeholder de saldo y su comando de cobro. Así la integración nunca se activa por detectar otro plugin de chat. Configura también `deposit` si quieres que el plugin pueda intentar revertir y verificar un cobro cuyo importe no coincida; sin ese comando, una retirada incorrecta se cancela y requiere revisión manual.

Símbolo: `currency.symbol` (por defecto ⛁).

---

## 8. El diseño de la tienda

El archivo `menus.yml` cambia posiciones, materiales, relleno y sonidos de los tres menús (principal, categoría y confirmación). Cada cambio se prueba con `/scosmetics reload`.

- `rows` (1 a 6 en menús configurables), `background` y `border` (materiales), `title` (MiniMessage; vacío = el de `lang/`). La tienda y las categorías usan 6 filas, y la confirmación 3, para mantener visibles sus controles.
- Posiciones (`slot`): se cuentan desde 0 arriba a la izquierda, de 9 en 9 (fila 1 = 0-8, fila 2 = 9-17…).
- `category.items-slots`: dónde van los cosméticos, ej. `"10-16,19-25,28-34,37-43"`.
- `shop.types.<tipo>.material`: cambia el icono de cada categoría.
- `shop.back-command`: `auto` (vuelve al menú de Source Chat si existe), `""` (solo cierra) o un comando sin barra.
- `confirm.enabled: false`: compra directa sin pantalla de confirmación.
- `sounds`: un sonido por acción (`"clave volumen tono"`), o `none`.

Si algo queda mal, `/scosmetics check` dice qué corregir. Para volver al diseño original borra `menus.yml` y recarga.

Los textos de los botones y mensajes están en `lang/es.yml` y `lang/en.yml` (elige con `language:` en config.yml; copia uno para añadir otro idioma).

---

## 9. Integración

Sección `integration:` de `config.yml`. Valores: `auto` · `on` · `off`.
`auto` significa **"solo si Source Chat no está instalado"** (Source Chat ya se encarga de mostrarlo).

| Ajuste | Qué hace |
|---|---|
| `display-name` | Pone el color de nombre en el nombre visible del jugador |
| `tab` | Prefijo, tag y color de nombre en la lista de jugadores (`tab-format` lo define) |
| `join-quit` | Aplica los mensajes de entrada/salida equipados |
| `chat-color` | Aplica el color de chat al texto de los mensajes |
| `chat-format` | Formato de chat propio con prefijo y tag (`off` por defecto: actívalo solo si **no** tienes plugin de chat) |
| `sourcechat-refresh` | Avisa a Source Chat al equipar (`auto` = solo si está instalado) |
| `on-change-commands` | Lista de comandos de consola a ejecutar al cambiar algo; `%player%` es el jugador |

**Regla de oro:** solo un plugin debe encargarse de cada cosa. Si tu plugin de chat ya pone prefijos con `%sourcecosmetics_prefix%`, deja `chat-format: off`. Si tu plugin de tab (por ejemplo TAB) maneja la lista de jugadores, pon `tab: off` y `display-name: off`; `auto` solo reconoce SourceChat, no detecta automáticamente todos los plugins externos.

Con SourceGames, `effects.respect-sourcegames-session: true` (por defecto) oculta partículas, estelas y glow cosmético mientras el jugador tenga la marca `sourcegames:active-session`. Con SourceAdmin, `effects.hide-when-sourceadmin-vanished: true` (por defecto) oculta esos efectos mientras exista `sourceadmin:vanished`, para que las partículas no revelen al staff en vanish. Ambas integraciones son contratos opcionales por metadatos Bukkit: SourceCosmetics no depende de esos plugins y sigue funcionando si no están instalados.

El título de entrada lo muestra SourceCosmetics en modo independiente. Si SourceChat está instalado, SourceCosmetics publica título, subtítulo y audiencia por metadatos, y SourceChat lo muestra después de su MOTD para evitar que ambos títulos compitan (`titles.audience`: `self` = solo quien entra, `all` = todos).

---

## 10. PlaceholderAPI

Instala PlaceholderAPI y usa estas variables en cualquier plugin que las acepte:

| Variable | Resultado |
|---|---|
| `%sourcecosmetics_prefix%` | Prefijo equipado (con colores) o vacío |
| `%sourcecosmetics_tag%` | Tag equipado o vacío |
| `%sourcecosmetics_namecolor%` | Primer color del color de nombre, como `&#rrggbb` |
| `%sourcecosmetics_chatcolor%` | Primer color del color de chat, como `&#rrggbb` |
| `%sourcecosmetics_joinmsg%` / `_quitmsg%` | Mensaje de entrada / salida |
| `%sourcecosmetics_<tipo>_mini%` | El valor en MiniMessage (para plugins que lo usan) |
| `%sourcecosmetics_<tipo>_plain%` | Texto sin colores |
| `%sourcecosmetics_<tipo>_id%` · `_name%` | Id y nombre del cosmético |
| `%sourcecosmetics_coins%` | Saldo de la tienda del jugador |
| `%sourcecosmetics_owned%` · `_equipped%` | Cuántos tiene · cuántos lleva puestos |

`<tipo>` es: `prefix`, `tag`, `namecolor`, `chatcolor`, `joinmsg`, `quitmsg`, `jointitle`.
Los degradados se convierten a colores sueltos (`&#rrggbb`) en las variables normales; usa `_mini` si tu plugin entiende MiniMessage.

---

## 11. Comandos y permisos

**Jugadores** (`sourcecosmetics.use`, activo para todos):

| Comando | Qué hace |
|---|---|
| `/cosmetics` (`/tienda`) | Abre la tienda. `/cosmetics tag` abre una categoría. `/shop` queda reservado para SourceEconomy en el ecosistema Source. |
| `/prefix` `/tag` `/namecolor` `/chatcolor` `/joinmsg` `/quitmsg` `/jointitle` | Abren su categoría. `/tag <id>` equipa, `/tag off` quita, `/tag buy <id>` compra |

**Administración** (`sourcecosmetics.admin`, por defecto solo OP) — `/sourcecosmetics` (alias `/scosmetics`, `/scos`):

| Comando | Qué hace |
|---|---|
| `reload` · `info` · `check` | Recargar · estado · autocomprobación |
| `list <tipo>` | Lista los cosméticos de un tipo |
| `add <tipo> <id> <precio> <formato>` | Crea uno a mano |
| `price <tipo> <id> <precio>` | Cambia el precio |
| `toggle <tipo> <id>` · `remove <tipo> <id>` | Activa/desactiva · borra |
| `give` / `take <jugador> <tipo> <id>` | Regala / quita un cosmético |
| `test <jugador> <tipo> <id>` | Lo equipa sin comprarlo (se pierde al salir) |
| `reset <jugador>` | Borra sus compras y equipados |
| `quick <tipo> [lista]` · `quick scan` | Configuración rápida |
| `import` | Trae datos de Source Chat 3.x |
| `coins give\|take\|set\|balance <jugador> [n]` | Monedas internas |

Un cosmético con `permission: algo.vip` solo aparece y puede usarse por quien tenga ese permiso. El permiso no lo vuelve gratuito: el precio sigue aplicándose salvo que sea 0.

**Importante para los rangos:** los prefijos ya no se generan con nombres ficticios como Rookie, Pro o Dragon. Crea en `cosmetics/prefix.yml` un cosmético por cada rango real de tu servidor y usa el mismo nombre visible del grupo. Puedes ofrecer varios diseños para el mismo rango usando distintos `id`, pero todos deben mostrar el mismo nombre real y llevar el permiso de ese rango. Ejemplo:

---

## 12. Venir de Source Chat 3.x

Si tenías la tienda dentro de Source Chat 3.x, tus compras **no se pierden**:

1. Actualiza Source Chat a la 4.0 y pon también SourceCosmetics.
2. Reinicia. En la consola verás: *"Se encontraron datos de SourceChat…"*.
3. Escribe `/scosmetics import` (puedes repetirlo sin duplicar nada).

Importa tu catálogo (`plugins/SourceChat/cosmetics/*.yml`), las compras y lo equipado de cada jugador. No borra nada de Source Chat. Si también quieres seguir usando las monedas antiguas de Source Chat, configura `currency.type: command` con `%sourcechat_coins%` y `sourcechat coins take %player% %amount%`; de lo contrario, `auto` usará Vault o las monedas internas de SourceCosmetics.

---

## 13. Autocomprobación

`/scosmetics check` revisa: el catálogo (formatos inválidos, tipos vacíos), la moneda (Vault, comando de cobro), la integración (PlaceholderAPI, Source Chat, valores de `integration:`), los ajustes de `config.yml` y el diseño de `menus.yml` (posiciones fuera del menú). Cada problema trae la solución.

Protecciones automáticas: datos guardados de forma atómica (nunca quedan a medias), el plugin no depende de Vault ni de Source Chat para arrancar, y el cobro por comando se verifica antes de entregar.

---

## 14. Solución de problemas

| Problema | Solución |
|---|---|
| Los prefijos no salen en el chat | Tu plugin de chat debe usar `%sourcecosmetics_prefix%` (sección 4), o activa `integration.chat-format: on` si no usas ninguno |
| Un jugador no puede comprar | Revisa `/scosmetics check` (moneda) y que tenga saldo: `%sourcecosmetics_coins%` |
| "El comando de cobro no restó el saldo" | Prueba tú el comando de `currency.command.withdraw` en la consola y corrígelo |
| Aparece doble prefijo | Dos plugins aplican lo mismo: deja `chat-format: off` o quita el placeholder de uno |
| El tab no cambia | Pon `integration.tab: on`, o si lo maneja otro plugin usa `%sourcecosmetics_prefix%` allí |
| Un cosmético no aparece | Revisa que `enabled: true`, que tenga `value` y escribe `/scosmetics reload` |
| Los colores salen raros en el tab | Los degradados se convierten a colores sueltos en plugins sin MiniMessage |

---

## 15. Para programadores

SourceCosmetics publica en cada jugador estos **metadatos** (texto MiniMessage; el metadato no existe si no hay nada equipado):

`sourcecosmetics:prefix` · `:tag` · `:namecolor` · `:chatcolor` · `:joinmsg` · `:quitmsg` · `:jointitle`

```java
for (MetadataValue v : player.getMetadata("sourcecosmetics:prefix")) { String mini = v.asString(); }
```

- Se publican **antes** de que otros plugins manejen `PlayerJoinEvent` (prioridad `LOWEST`) y se retiran después de `PlayerQuitEvent` (`MONITOR`).
- Al cambiar algo se ejecutan los comandos de `integration.on-change-commands`.
- El texto debe interpretarse con MiniMessage **restringido** (colores y estilos); `<player>` es el nombre en los mensajes de entrada/salida.
- No hace falta depender de este `.jar`.

---

## 16. Límites conocidos y glosario

**Límites:** el color de nombre y el tab propios usan el nombre visible estándar (otros plugins de tab pueden pisarlos: usa `off` y los placeholders). `auto` solo detecta SourceChat; no puede inferir de forma fiable qué plugin externo controla tab/display name. Las estelas se aplican a flechas/proyectiles de tipo `AbstractArrow`; el glow integrado es el contorno vanilla blanco. SourceGames puede suprimir efectos cosméticos durante partidas y SourceAdmin puede ocultarlos durante vanish mediante marcas Bukkit opcionales, sin dependencias obligatorias. `/shop` pertenece a SourceEconomy; SourceCosmetics usa `/cosmetics` o `/tienda`. Un solo idioma por servidor (`language:`).

| Palabra | Significa |
|---|---|
| **Cosmético** | Objeto de la tienda que cambia cómo se ve el jugador |
| **MiniMessage** | Formato de colores como `<gold>texto</gold>` |
| **Placeholder** | Variable como `%sourcecosmetics_prefix%` que otro plugin reemplaza |
| **Metadato** | Dato que un plugin deja "pegado" al jugador para que otros lo lean |
| **Vault** | Puente que permite a los plugins usar el dinero de tu plugin de economía |

## Colección y cosméticos avanzados (actualización)

- El chat/tab usa el orden `<prefix><name> <tag>`: prefijo antes del nombre y tag después. El jugador puede ocultar su prefijo desde el menú.
- Cada cosmético admite `permission` para restringir su visibilidad y uso por rango. Ejemplo en `cosmetics/prefix.yml`:

```yaml
items:
  member:
    name: MEMBER
    value: "<gray>MEMBER"
    price: 0
    icon: NAME_TAG
    rarity: common
    permission: "sourcecosmetics.rank.member"
    enabled: true
```

Asigna `sourcecosmetics.rank.member` al grupo MEMBER con tu plugin de permisos. Los cosméticos sin permiso son visibles para todos.

- El menú principal muestra la cabeza del jugador, progreso, rarezas, circulación total y saldo. Los menús usan una identidad visual de degradados, iconografía y textos breves.
- Leaderboard: ranking global y filtros por tipo; se reconstruye como máximo una vez por minuto para cada filtro.
- Wardrobe: tres conjuntos juntos en una ventana compacta de tres filas, con espacios reducidos y un icono distinto para cada conjunto. Click izquierdo guarda el equipamiento actual y click derecho aplica el conjunto (solo cosméticos que el jugador todavía puede usar).
- En la categoría Prefijos, el primer espacio permite mostrar/ocultar el rango; los demás espacios contienen los estilos del rango.
- Scarcity Scout: ordena el catálogo por unidades actualmente en circulación y muestra el último serial emitido y el serial del jugador.
- Official Cosmetic Shop: catálogo unificado con vista previa, precio, rareza y circulación.
- Límite global de unidades por cosmético en `config.yml`:

```yaml
limits:
  "prefix:member": 50
  "tag:founder": 10
```

`0` o una clave ausente significa ilimitado. La circulación cuenta propietarios actuales; los seriales emitidos no se reutilizan.

- Nuevos tipos: `particle`, `arrowtrail` y `glow`. Partículas y estelas aceptan nombres de `org.bukkit.Particle` (por ejemplo `END_ROD`, `FLAME`, `SOUL_FIRE_FLAME`). El glow integrado usa el contorno vanilla blanco para no apropiarse del scoreboard/equipos de otros plugins. Los glows de colores y animados de AxGlow son una función de ese plugin; su documentación pública describe una API de desarrollador todavía en construcción, por lo que SourceCosmetics no simula una integración de color que no puede garantizar.

