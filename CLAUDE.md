# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Bookstore order management backend (pedidos) for "Libros Mario". Spring Boot 3.3.5 REST API with JWT authentication, built on Java 17 and Gradle.

## Build & Run Commands

```bash
# Build (skipping tests)
./gradlew clean build -x test

# Build with tests
./gradlew clean build

# Run locally (requires MySQL, see Local Development below)
./gradlew bootRun --args='--spring.profiles.active=local'

# Run tests (uses H2 in-memory, no MySQL needed)
./gradlew test

# Run a single test class
./gradlew test --tests "com.librosmario.pedidos.service.PedidoServiceTest"

# Docker build & run
docker build -t pedidos .
docker container run --rm -p 8080:8080 pedidos
```

The Gradle wrapper (`gradlew`) is included. No global Gradle install required.

## Local Development

Start MySQL with Docker, then run with the `local` profile:

```bash
docker run -d --name pedidos_database -p 1218:3306 \
  -e MYSQL_ROOT_PASSWORD=nat74tam -e MYSQL_DATABASE=librosmario mysql:5.7

# First time only: insert required roles
docker exec -i pedidos_database mysql -uroot -pnat74tam librosmario -e "
INSERT INTO roles (id, name) VALUES (1, 'ROLE_ADMIN');
INSERT INTO roles (id, name) VALUES (2, 'ROLE_USER');
"
```

The `local` profile (`application-local.properties`) points MySQL to `localhost:1218` and sets the Luongo import path to `./data/`.

## Architecture

Layered Spring Boot application. Base package: `com.librosmario.pedidos`

```
controller/   → REST endpoints (6 controllers)
service/      → Business logic with JPA Specifications for dynamic queries
repository/   → Spring Data JPA repositories (also auto-exposed via Spring Data REST)
entity/       → JPA entities mapped to MySQL tables (prefixed: pe_, pi_, cl_, cg_, ed_, re_)
security/     → JWT authentication filter, token provider, UserDetailsService
batch/        → Spring Batch jobs for CSV catalog imports (Luongo distributor files)
config/       → Spring configs (CORS, repository ID exposure, security, auditing)
payload/      → Request/response DTOs
exception/    → Custom exceptions with @ControllerAdvice handlers
```

### Key API Routes

- `/api/auth/login`, `/api/auth/signup` — Authentication (JWT)
- `/pedidos/` — Order management (custom controller + Spring Data REST)
- `/clientes/` — Customer management
- `/catalogos/` — Book catalog with CSV import (`POST /catalogos/import`)
- `/pedidosADistribuidoras/` — Distributor order management
- `/remitos/` — Remitos (returns to distributors and consignment movements)
- `/remitos/consignacion/estadocuenta` — Outstanding consignment balance per shop and title
- `/remitos/consignacion/liquidar` — Settle a shop's account
- `/remitos/{id}/recibo` — Register a payment (full or partial, `monto` optional) of a sale remito
- `/comercios/` — Consignment points of sale
- `/ventas/` — Counter sales
- `/api/user/me` — Current user info

All repositories are also auto-exposed as REST endpoints via Spring Data REST with HATEOAS at paths defined by `@RepositoryRestResource` (e.g., `/librospedidos/` for PedidoItem, `/pedidosdistribuidora/` for PedidoDistribuidora, `/distribuidoras/` for Distribuidora).

### Entity Relationships

```
Pedido (1) ──OneToOne──── (1) Cliente
   │
   └──OneToMany (cascade ALL)── (*) PedidoItem
                                      │
                                      ├──OneToOne── Distribuidora (pedidoAeditorial)
                                      └──ManyToMany── (*) PedidoDistribuidora ──ManyToOne── Distribuidora

Remito ──OneToMany── (*) RemitoItem ──ManyToOne── Catalogo
   ├──ManyToOne── Distribuidora   (re_tipo = DEVOLUCION)
   ├──ManyToOne── Comercio        (re_tipo = CONSIGNACION | RETIRO | VENTA_CONSIGNACION)
   └──OneToMany ── Recibo         (only on VENTA_CONSIGNACION, zero or more payments)

Venta ──OneToMany── (*) VentaItem
   └──OneToMany── (*) VentaPago   (the medios besides the main one)

User ──ManyToMany── Role (ROLE_ADMIN, ROLE_USER)
```

Entities extend `DateAudit` (createdAt/updatedAt) or `UserDateAudit` (adds createdBy/updatedBy) for automatic JPA auditing. JPA metamodel classes (`Cliente_`, `Pedido_`, `PedidoItem_`) are used in Specification queries.

### Remitos: four flows, one entity

`Remito` covers four business flows, told apart by `re_tipo`:

| `re_tipo` | Meaning | Destinatario |
|---|---|---|
| `DEVOLUCION` | books returned to a distributor | `re_distribuidora_ed` |
| `CONSIGNACION` | books delivered on consignment to a point of sale | `re_comercio_cm` |
| `RETIRO` | unsold copies coming back from the shop | `re_comercio_cm` |
| `VENTA_CONSIGNACION` | copies the shop sold and now owes for | `re_comercio_cm` |

Exactly one destinatario FK is set; `RemitoService.normalizarDestinatario` nulls the other. A null `re_tipo` counts as `DEVOLUCION` (rows predating the V5 migration).

Because the destinatario is nullable, `RemitoSpecifications` **must** use `JoinType.LEFT`. An inner join drops half the remitos from the whole query, not just from that predicate — the OR-based `findByAny` would silently lose every consignment remito.

`ComercioRepository.resumenDeConsignacion` feeds the shop dropdown with how many copies each one currently holds. It is computed per request and **deliberately not cached**: one aggregate query over every shop costs a couple of milliseconds, while a cache would need invalidating on every delivery, pickup, sale, settlement and price change — and missing one would show a wrong number with nothing failing. Its `LEFT JOIN` is what keeps shops with nothing out in the list; without it they would vanish and could not be picked to deliver to.

### Consignment settlement

There is **no inventory anywhere in this system** — `Catalogo` is the distributor's price list and `Venta` deducts nothing. The consignment balance is the only stock-like ledger, and it is *derived*, never stored:

```
saldo en la calle = CONSIGNACION − RETIRO − VENTA_CONSIGNACION
```

That signed aggregation is `RemitoItemRepository.estadoCuentaConsignacion`, whose `HAVING` drops settled titles. Its date filter applies **only to deliveries**: bounding the deductions too would exclude later retiros/ventas and inflate the balance.

`LiquidacionConsignacionService.liquidar` closes a shop's account in one all-or-nothing transaction. It re-reads the balance from the database (never trusting the screen, which may be stale) and aggregates **both sides by title key** before comparing, so two rows of the same book cannot each pass individually and overdraw together. The key is ISBN **and** title, matching the SQL grouping: keyed on ISBN alone, two different books that share an ISBN share a balance — not hypothetical, since half the catalog has its ISBN stored in scientific notation (`9.78987E+12`) and unrelated titles collide.

`Comercio.cm_comision` is the shop's cut (0-100). **Every new field on `Comercio` must also be copied in `ComercioService.update`** — the service predates the column and silently dropped it, so the form saved without complaint and every shop stayed at no commission, quietly billing cover price. The commission is copied onto `re_comision` at settlement time and `Recibo.rc_monto` is frozen likewise: renegotiating a percentage must never rewrite the money on an already-signed document.

A settlement can also take a **discount in money**, not a percentage (`descuento`, frozen on `re_descuento`, V33): `Remito.getNetoAPagar()` is cover total minus the commission minus that amount, never negative, so saldo, pagado, payments, Resultado Mensual and `VentaConsignacionDTO.neto` all follow it. It must be ≥ 0 and ≤ the net after commission (`getNetoSinDescuento`), and is rejected when nothing was sold — a pure return has no sale remito to carry it.

Payments can be **partial**: shops deposit whatever they can, so a sale remito has zero or more recibos (V30 dropped the one-recibo unique key, whatever it was named — `uk_rc_remito` from V6 or Hibernate's `UK…`). Payment is optional at settlement (`montoPago`, empty = the whole net) and later via `POST /remitos/{id}/recibo?medioPago=&monto=` (no `monto` = whatever is still owed). `Remito.recibos` is the inverse side and every remito carries `cobrado`, `saldo` and `pagado` (saldo under half a cent — the net comes from a percentage and is rarely round); that is what makes unpaid sales findable at all, and `/remitos/consignacion/impagos` filters on `isPagado()` in Java, so a partly paid sale keeps showing up. A payment must be > 0 and ≤ the saldo; the remito is read with a pessimistic lock so two simultaneous payments cannot both pass against the old saldo. `emitirRecibo` adds the recibo to **both sides** by hand: saving only the owning side leaves an already-loaded remito without the payment. Each recibo is its own signed document; Caja and Cierre already summed recibos by `rc_fecha`, so partial payments land on the day they came in.

Consignment sales deliberately do **not** touch `ve_venta` — the Ventas section stays the till. They are still *listed* in Consulta de Ventas (`GET /ventas/consignacion`, `VentaConsignacionService`), built from the `VENTA_CONSIGNACION` remitos, same access rule as the rest of that screen, and never added to its totals. Each one carries `comision` and `neto` (total minus that commission), which is what the shop pays and what Caja receives.

The supplier account of a sold consigned book is copied at settlement from the delivery (`cuentaProveedorPorTitulo`). If the delivery had none, the sale item has none and never reaches Pendientes de Facturar — and the by-title fix (`PUT /remitos/consignacion/cuentaproveedor`) only touches deliveries of titles the shop still holds, so a title sold out could not be fixed at all. `PUT /remitoitems/{id}/proveedor` (admin, `VENTA_CONSIGNACION` items only, frozen once invoiced) fixes the sale item itself.

Prices can be updated after delivery. The new value goes to `ri_precio_actual`, **never over `ri_precio`**: the delivery remito was already signed and has to keep saying what price it went out at. The balance and the settlement use `coalesce(ri_precio_actual, ri_precio)`. `POST /remitos/consignacion/{id}/precios` pulls current prices from the catalog by ISBN and reports how many titles found no match — two titles sharing an ISBN get the same price, which is the limit of that shortcut and the reason manual editing has to stay.

The balance query orders by `TRIM(ri_nombre_libro)`: a good part of the catalog has titles stored with leading spaces, and without trimming those sort ahead of everything else and the listing looks unsorted. Note the `GROUP BY` still uses the raw title, so the same book delivered under both spellings shows as two lines — a leftover of the corrupted April import, same root cause as the scientific-notation ISBNs.

`GET /remitos/consignacion/estadocuenta/reporte` returns the same detail as an `.xlsx` (`ConsignacionReporteExcel`, built with the POI already on the classpath for catalog import).

### Database

- **Production/Dev**: MySQL 8.0 on port 1218, database `librosmario`
- **Tests**: H2 in-memory (`jdbc:h2:mem:db`), Flyway disabled — schema from Hibernate, seed rows from `src/test/resources/data.sql`
- **Schema management**: `spring.jpa.hibernate.ddl-auto=update` plus **Flyway** migrations in `src/main/resources/db/migration` for what `ddl-auto` cannot do (type changes, backfills, drops)
- **Manual schema additions**: `script_db.sql` (batch stats table, initial roles, PedidoItem column additions)

Migrations to date: V2 catalog code column type · V3 Spring Batch v4→v5 tables · V4 PedidoDistribuidora join table → direct FK · V5 consignment remitos (`cm_comercio`, `re_tipo`, `re_comercio_cm`) · V6 settlement (`cm_comision`, `re_comision`, `rc_recibo`) · … · V30 partial payments (drops the one-recibo-per-remito unique key) · V31 credit note applied to an invoice (`fa_aplicada_a_fa`) · V32 split payment of a sale (`ve_segundo_medio_pago`, `ve_monto_segundo_medio`) · V33 money discount at settlement (`re_descuento`) · V34 money discount on a counter sale (`ve_descuento`) · V35 any number of medios per sale (`vp_venta_pago`; the two V32 columns are backfilled into it and left unused).

Two rules that cost real debugging time:

- **Flyway runs before Hibernate DDL**, so a migration that backfills a new column must add the column itself rather than leaving it to `ddl-auto`.
- **`CREATE TABLE IF NOT EXISTS` is a trap for the same race.** If `ddl-auto` created the table first, the migration finds it there, does nothing, and records itself as successful — so the table keeps whatever Hibernate inferred. That is how `br_borrador` ended up with a `TINYTEXT` content column and no unique key while V8 said `MEDIUMTEXT`; it surfaced in production two days later. Prefer a migration that fails loudly, and when a table may already exist, follow up with explicit `MODIFY`/`ADD CONSTRAINT` statements (see V9) rather than trusting the `CREATE`.
- **Column types cannot be verified by the test suite.** Tests run on H2 with a Hibernate-generated schema, so a mapping that is wrong on MySQL can pass: `@Lob` on a `String` without an explicit `length` gives an unbounded CLOB on H2 and a 255-byte `TINYTEXT` on MySQL. Always set `length` explicitly on text columns, and assert the mapping (see `BorradorRemitoTest.laColumnaDelContenidoEsGrande`).
- **Guard every `ADD COLUMN` behind an `information_schema` check** (see the `pedidos_add_column` procedure in V6). MySQL has no `ADD COLUMN IF NOT EXISTS`, and in development `ddl-auto` creates the column as soon as the entity exists. If that happens before the migration is written, the bare `ALTER` fails, Flyway records the version as failed, and **the application refuses to start** until the row is deleted by hand. This happened while V6 was being written.

### Security

Stateless JWT authentication. Public endpoints: `/api/auth/**`, `/actuator/**`. All other endpoints require a valid JWT token in the `Authorization: Bearer <token>` header. Passwords hashed with BCrypt. Roles: `ROLE_ADMIN`, `ROLE_USER`.

### Dynamic Queries

Uses JPA Specification pattern (`JpaSpecificationExecutor`) for flexible search/filtering in `PedidoSpecifications`, `ClienteSpecifications`, `CatalogoSpecifications`, `RemitoSpecifications`. Search endpoints follow `findByAny` (OR logic) and `findByAll` (AND logic) naming conventions. Any optional association joined in a specification must be `JoinType.LEFT` (see `RemitoSpecifications`, `VentaSpecifications.clienteContains`): under OR, an inner join silently drops every row without it from the whole result. `/remitos/search/*` accepts `tipo` as a comma-separated list, so the consignment screen can ask for a shop's three movement types at once.

The ventas history (`/ventas/search/*`) is open to every user, but only `ROLE_ADMIN` sees all of it: everyone else gets only yesterday's and today's sales (any requested range is clipped to that, server-side) as `VentaHistorialDTO`, without supplier account, margin, profit or invoice. Statistics, export and delete stay admin-only.

### Batch Processing

Spring Batch imports semicolon-delimited CSV files from Luongo distributor. Two CSV formats exist:
- **Old format** (CatalogoCSV / CatalogoProcessor): 14 fields, derives ISBN from barcode
- **New format** (NewCatalogoCSV / NewCatalogoProcessor): 7 fields, uses ISBN directly

Triggered via `POST /catalogos/import` multipart file upload. File upload path configured via `pedidos.luongo.path`. Chunk size: 100, skip limit: 100. `JobCompletionNotificationListener` tracks import statistics in `bt_batchstatistics` table.

### Caja total and ganancia total

`ResultadoMensualDTO.posicion` (`PosicionService`) is the sum the shop used to do by hand, as of the end of the month: `cajaTotal` = the three account balances (`SaldoCajaService`) plus what the partners hold (minus the sum of their balances — a withdrawal moved the money, it did not spend it), and `gananciaTotal` = that minus unpaid invoices (computed like "Deuda total" in Facturas) minus `sinFacturar`, supplier books sold and not invoiced yet: the shop treats them as an unpaid invoice, since the money from the sale is already in the balances. A book leaves `sinFacturar` when an invoice is **assigned** to it, so between loading an invoice and assigning its books they count twice. Paid invoices are not subtracted again: the balances already did. It includes the opening balance, so it is **not** the month's result (`resultadoNeto`). Dollars come from the last cierre and are never added to pesos. Without a starting point both totals are null.

### Assigned amount of an invoice

`GET /cuentasproveedor/pendiente` also returns `facturasSinPagar` (unpaid invoices minus credit notes, except notes applied to an invoice already paid) and `deudaTotal` (that plus `montoPendiente`). The rule is written three times — there, `PosicionService.facturasPendientes`, and `deudaTotal` in the frontend's Facturas screen; change them together.

`Factura.montoAsignado` is transient: what the books already assigned to it add up to (till sales plus consignment sales, one grouped query each in `FacturaService.completarMontoAsignado`). Pendientes de Facturar needs it because an invoice can be assigned in more than one go. The two queries repeat the formula of `getMontoAFacturar` in `VentaItem` and `RemitoItem`; change them together.

### Gastos and Caja

Every manually loaded `Gasto` requires `ga_medio_pago`, which is what subtracts it from that account in the Caja summary. Paying a COMPRA invoice also creates a `Gasto` (MERCADERIA), but that one carries `ga_factura_fa` and **no medio**: the payment already leaves Caja through the paid-invoices column, so Caja must exclude it or the same money is subtracted twice. Gastos predating V26 have neither and show in the Caja detail as "sin medio" without touching any account.

A credit note (`fa_nota_credito`) is applied to **one invoice of the same supplier account** (`fa_aplicada_a_fa`, V31; `POST|DELETE /facturas/{id}/aplicar`), paid or not. That invoice then leaves Caja for its amount **minus** its notes (`totalNotasCreditoPorMedio` is added back per medio, and the detail row says which note), and its MERCADERIA Gasto is the net too — adjusted in place when a note is applied to or removed from an invoice already paid, so the month it was paid gets corrected. Before V31 `fa_aplicada` was a loose checkbox ("ya la apliqué a un pago") that said nothing about which payment, and Caja subtracted the full invoice: the shop deducts these notes from cash payments, so the cash balance came out short. Notes still carrying that old tick with no invoice are shown as such until someone picks the invoice. Rules: notes on one invoice cannot exceed its amount, an applied note's amount cannot be edited, an invoice cannot drop below its notes, a note already used in a paid invoice cannot be deleted, and deleting a pending invoice frees its notes. An invoice whose notes cover its whole amount is **saldada**: `/pagar` takes no medio then (it is required otherwise), it stays paid with `fa_medio_pago` null, creates no Gasto and has no Caja detail row — no money moved. Removing or moving a note off such an invoice is rejected, since it would leave a paid amount that leaves no account. `POST /facturas/{id}/notacredito` (numero, fecha, monto) is the shortcut from the invoice: it creates the note with the invoice's account and type and applies it, in **one transaction**, so a note over what is left is rejected without leaving a loose note behind (the test for that runs with `Propagation.NOT_SUPPORTED`, since the test class's own transaction hides the rollback). `descuentoNotasCredito`, `montoAPagar`, `aplicadaAFacturaNumero` and `aplicadaAFacturaPagada` are transient, filled by `FacturaService.completarNotasCredito` with two queries per list.

A pedido's seña is money in: `pe_medio_pago` (V28) says which account, and Caja adds `pe_senia` there on the pedido's date (`senias` column, `SENIA` detail rows). The sale that hands the books over links the pedido (`ve_pedido_pe`, unique) and the server copies the seña into `ve_senia`. `ve_total` stays the full ticket — that is what was sold, and ventas reports and Resultado Mensual use it — while Caja and Cierre de Caja count `ve_total - ve_senia`, because that part already came in with the pedido. Pedidos predating V28 have no medio and Caja ignores their seña, as it always did. `/pedidos/seniasSinRetirar` also sends each pedido's books with their price (`items`), so the sale screen loads them on its own: without them the sale had a total of 0 and "a cobrar" came out as minus the seña, which read as the seña being rounded.

A counter sale can take a **discount in money** (`ve_descuento`, V34): the server validates it (≥ 0, ≤ the sum of the lines) and stores `ve_total` **already discounted** — lines minus discount, i.e. what it was actually sold for. That is deliberate: Caja, Cierre, `totalPorMedioPago`, `resumen` and every other reader of `ve_total` get it right without being touched. The line-based queries cannot see it, so it is subtracted separately: `ventasPorDia` per day (`descuentosPorDia`) and Resultado Mensual from `ventasMostrador` (`totalDescuentos`) — the whole discount comes out of our margin, since a supplier's book is paid for at the same price. With a seña, the discount lowers the total and therefore what is left to collect.

A sale can be paid with **any number of medios** (V35, `vp_venta_pago`): each row of `Venta.otrosPagos` is another medio with its part, and the part of the main one (`ve_medio_pago`) is derived (`total - senia - sum of parts`), never stored. Empty for a single medio. No medio repeats, each part is > 0, and **the amounts must add up exactly to what is collected**: the request must carry the main medio's amount too (`montoPrincipal`, input only). Giving it the remainder silently booked money the customer had not paid. `VentaRepository.totalPorMedioPago` combines three sums instead of joining, since a join would repeat `ve_total` once per part; the Caja detail shows one row per medio. `segundoMedioPago`/`montoSegundoMedio` are still accepted **on input only**, for a tab left open since before V35: ignoring them would silently book everything to the main medio. For the same reason the backend has to be deployed before the frontend.

Caja's per-medio summary is **movements within the chosen range**, so it changes with the range; the number to check against counted money is a **balance**, and that is `SaldoCajaService`: the balance of each account is a counted starting point plus the movements since. The starting point (the "ancla") is the most recent of the last cierre before the month and a `SaldoInicialCaja` (`si_saldo_inicial`, V29: what each account held at the **start** of a given day), so control can begin mid-month — production went live on 8 Dec 2026. A cierre wins a tie. When the ancla falls inside the requested period, movements count from it (`desde`), since nothing before it can be compared. Accounts are not medios: credit card, debit card and BBVA transfer all land in `BANCO`; dollars are counted but have no computed balance (they never enter through sales or leave through gastos), so they are excluded from `totalContado` and the difference. Without a previous cierre, `saldoTeorico`/`diferencia` are null on purpose: comparing a count against one month's movements alone reported the whole opening balance as "sobra". Movements come from `CajaService.resumen` so Caja and Cierre can never disagree; that is also why every Caja bound covers the full last day — chained periods must not lose anything at the seam.

Manual Caja movements (`mc_movimiento_caja`) and partner movements (`ms_movimiento_socio`) arrive as a day only: `FechaMovimiento.alCargar` stamps the current time when that day is today, so they sort among the day's sales in Caja, and leaves 00:00 for any other day, whose hour nobody knows.

`Gasto.fecha` is bound straight from JSON, so it uses `FechaLocalDeserializer`: Jackson's default reads `yyyy-MM-dd` as UTC midnight, which on this server (UTC-3) is the previous day.

### Remito drafts

`BorradorRemito` (`br_borrador`, migration V8) holds a remito being loaded, one row per user and `tipo`, upserted by the autosave. The content is stored **opaque**, exactly as the screen sends it, so adding a field to the items does not force migrating half-loaded drafts.

It deliberately lives in its own table rather than as a state on `Remito`: a draft sharing the remito table would have to be excluded from every query, and missing one would contaminate the consignment balance.

### Version reporting

`/actuator/info` is public on purpose — it is the only way to tell which version an environment is running. The chain is `release.yml` → `--build-arg BUILD_VERSION` → `ENV INFO_APP_VERSION` in the Dockerfile → `info.app.version` here; outside the image it falls back to `dev`.

Publishing `info.*` needs `management.info.env.enabled=true`: since Spring Boot 2.6 that contributor is off by default, so the properties can be defined and the endpoint still answers `{}` — which is exactly what happened, unnoticed, because an endpoint going empty breaks no build.

`ActuatorInfoTest` asserts against the properties **file** rather than the running context: `src/test/resources/application.properties` shadows the main one (same classpath location), so no context-based test can see the configuration that actually ships.

### Logging

Uses Log4j2 (Logback excluded from dependencies). Local profile uses `log4j2-local.xml` config.

## Test Configuration

Tests use H2 in-memory database (configured in `src/test/resources/application.properties`). Test classes exist for service and repository layers under `src/test/java/com/librosmario/pedidos/`. Tests cover order creation, distributor order confirmation, and repository queries.

## Deployment

Multi-stage Docker build: Eclipse Temurin JDK 17 for build (Gradle wrapper downloads Gradle), Eclipse Temurin JRE 17 Alpine for runtime. The container loads external config from `/aplicaciones/pedidos/config/application.properties`. Jenkins pipeline defined in `Jenkinsfile`.
