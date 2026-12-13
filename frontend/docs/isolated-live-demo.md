# Isolated Live Demo

## Purpose

The demonstration is designed for recruiters and technical reviewers.
It presents the fictional WJ Logistics company without requiring
company registration or sharing private operator credentials.

## Isolation decisions

The private application and public demonstration must use separate
deployment configurations, database resources and authentication
boundaries.

Each demonstration visitor receives an independent synthetic workspace
identifier. All future demo operations, vehicle records, dispatch
commands and tracking events must be scoped to that workspace by
server-side authorization.

A workspace identifier supplied by a browser must never be accepted
as proof of workspace ownership.

Demo credentials must not grant access to private authentication or
private operations endpoints.

## Session foundation

The Identity Service contains an isolated demo session domain,
application service and PostgreSQL persistence adapter.

- Temporary workspace lease: 30 minutes.
- Provisional maximum active session count: 20.
- Random credential: 256 bits of entropy.
- Credential format: opaque and distinct from private JWTs.
- Credential persistence: SHA-256 digest only.
- Workspace identifier: server-generated UUID.
- Explicit revocation and expiration checks.
- Transactional admission capacity enforcement across instances.

The demo migration is located in `db/demo-migration`, outside the
private Identity Service migration location.

The demo adapter is not registered as an application component.
It must be explicitly wired to a dedicated demo data source before
public admission is enabled.

All service instances sharing a demo database must use the same
capacity configuration and synchronized clocks.

## Validation

PostgreSQL Testcontainers exercise credential issuance, digest
persistence, visitor identity isolation, expiration, revocation,
database constraints and concurrent admission.

No private identity database is used by these tests.

## Local HTTPS Edge in Docker Compose

Apply `compose.demo.edge.yml` after `compose.demo.yml`,
`compose.demo.runtime.yml` and `compose.demo.transit.yml` in the isolated
demo project. The `demo-edge` service joins only the internal transit network
and starts after the demo server passes its health check. Its HTTPS listener
binds to `127.0.0.1:8443` inside the container with no published port.

Set `WJ_DEMO_EDGE_IMAGE` to a local image built with
`infra/demo/Dockerfile.edge`. The build context contains the Dockerfile,
`DemoEdgeMain.java` and the packaged gateway JAR named `api-gateway.jar`.
Set `WJ_DEMO_EDGE_ORIGIN` to the canonical HTTPS origin accepted by the demo
browser routes.

Keep the TLS files outside the repository, readable by the container user
(`10001:10001`), and provide their paths through the following variables.

| Variable                         | File                                                                                 |
| -------------------------------- | ------------------------------------------------------------------------------------ |
| `WJ_DEMO_EDGE_TLS_IDENTITY_FILE` | PKCS12 with one private key entry and a certificate valid for IP address `127.0.0.1` |
| `WJ_DEMO_EDGE_TLS_PASSWORD_FILE` | PKCS12 password as exactly 64 lowercase hexadecimal characters, without a newline    |
| `WJ_DEMO_EDGE_TLS_TRUST_FILE`    | X.509 certificate trusted by the local HTTPS probe                                   |

The Edge health check uses the configured certificate to verify HTTPS and
route isolation on loopback. The demo server's own health check verifies
database readiness. The demo PostgreSQL service uses `unless-stopped`,
matching the demo server, so both can recover after Docker restarts.

### Local HTTPS validation on 2026-12-11

The Edge, demo server and PostgreSQL passed their health checks. The Edge
negotiated TLS 1.3 and reached the demo server through the internal transit
network. No host ports were published.

| Request to `/api/demo/v1/session` | Result                                                              |
| --------------------------------- | ------------------------------------------------------------------- |
| `POST`                            | `201 Created` with a `Secure`, `HttpOnly`, `SameSite=Strict` cookie |
| `GET` with the session cookie     | `200 OK` with the same workspace ID                                 |
| `DELETE` with the session cookie  | `204 No Content` with the cookie cleared                            |
| `GET` with the revoked credential | `401 Unauthorized`                                                  |

A read-only PostgreSQL query confirmed that the test session was revoked.
The temporary client was removed after the check, and the existing
containers retained their IDs, images, states, networks and port bindings.

## Visitor frontend on the HTTPS Edge

From `frontend`, build the isolated bundle with `npm run build -- --mode demo`.
Set `WJ_DEMO_FRONTEND_DIST` to the absolute path of that build directory and
add `compose.demo.frontend.yml` after `compose.demo.edge.yml`. The optional
overlay mounts the bundle read-only and serves it on the existing HTTPS
listener. Use the configured HTTPS origin inside the Edge's network namespace.

At `/demo`, the visitor can open a session without an account, reload to
resume the same session, and end it. The browser sends same-origin requests
to `/api/demo/v1/session` and handles the `HttpOnly` demo cookie. The isolated
frontend serves the institutional pages and their assets. The private login
and private API routes remain outside the demo Edge.

### Browser validation on 2026-12-11

The visitor flow passed in Chromium against both a disposable Compose stack
and the running local demo. Chromium trusted the configured certificate and
negotiated TLS 1.3. The browser ran inside the Edge network namespace.

| Visitor action                     | Observed result                                           |
| ---------------------------------- | --------------------------------------------------------- |
| Start the demo from `/demo`        | `201 Created` and an active session                       |
| Reload while the session is active | `200 OK` with the same workspace ID                       |
| End the session from the interface | `204 No Content` and the demo cookie cleared              |
| Reload after ending the session    | `401 Unauthorized`, with the start action available again |

The session cookie was `Secure`, `HttpOnly` and `SameSite=Strict`. The
credential stayed out of Web Storage, and a read-only PostgreSQL query
confirmed the test session was revoked. Portuguese navigation and the mobile
layout passed, and `/login` and the private vehicle API returned `404`.
The local demo services stayed healthy with no host ports published, and
the private containers retained their IDs, states, networks and port bindings.

## Visitor operations overview

`GET /api/demo/v1/workspace` returns the current visitor's synthetic delivery
scenario after the Edge verifies the session cookie with the demo server.
The workspace ID comes from that authorization result. The scenario is
read-only and repeatable for the same session, with simulated deliveries
between Spanish cities. The frontend derives the summary from those
deliveries and clears it when the visitor ends the session.

Visitors can select a delivery to see its status and ordered simulated stops.
`GET /api/demo/v1/workspace/deliveries/{id}` selects the delivery from the
workspace authorized by the session cookie. A delivery missing from that
workspace returns `404`, including IDs from another visitor. An inactive
session returns `401`.

The delivery detail displays a map of mainland Spain. It connects the demo's
ordered stops with illustrative segments. When a visitor opens an in-transit
delivery, the browser moves the vehicle from the position in the authorized
detail response to the destination over 12 seconds of playback. The visitor
can pause and resume. With reduced motion enabled, playback starts paused.
Planned deliveries stay at the departure point, and delivered vehicles stay
at the destination. The Edge serves the map geometry in the frontend bundle.

The map displays the remaining distance along the ordered geographic segments
and estimates the remaining travel time at a simulated speed of 80 km/h.
Both values follow the same progress as the vehicle marker. They hold while
playback is paused and show zero distance and arrival at the destination.
Planned deliveries show the full distance and wait for departure.

When the vehicle reaches the destination, the browser marks that delivery as
delivered in its detail, in the list and in the overview totals. The history
shows completed deliveries with their recorded arrival times in the browser's
time zone, newest first. Visitors can reopen a completed delivery from the
history to review its route, vehicle at the destination and recorded arrival
time. The detail uses the same workspace-authorized request as the delivery
list. The search filters that visitor's completed deliveries by partial code
or destination city and ignores case and accents. The arrival period uses
inclusive start and end dates in the browser's time zone. Either date can be
left blank. Today, Last 7 days and Last 30 days fill both dates, including
today in each range. The shortcut is highlighted when its range matches
both date fields. A custom or cleared period leaves all shortcuts unselected.
The history summary shows the current search, arrival period, sort order and
number of deliveries matching the visitor's filters, including zero results.
The filter controls start expanded in a new session. Visitors can collapse
them while keeping the summary and filtered results visible. The panel
restores its expanded or collapsed state after a reload in the same session.
It shows the shortcut or custom dates, including ranges with only a start or
end date, and indicates when the search or period is clear. The period
combines with the search and includes deliveries with a recorded arrival time.
The buttons beside the summary can clear the search or arrival period
separately, or clear both, even while the panel is collapsed. They preserve
the selected order and the panel state. The tab restores the search, dates and
order after a reload in the same authorized demo session. Ending the session
clears these preferences, and a new workspace starts with the default values.
The history defaults to newest arrivals first and can be switched to oldest
first. The Restore default sort button beside the summary restores newest
arrivals first even when the panel is collapsed. It preserves the search,
dates and panel state. Restore default filters clears the search and both
dates and restores newest arrivals first in one action. Undo restores the
previous search, dates and sort order even after a page reload in the same
visitor session. After Undo, Redo reapplies the defaults and makes Undo
available again. The available action survives a reload in the same
session. Editing a filter or ending the session clears the action. These
actions keep the panel expanded or collapsed. With focus in the history,
Ctrl+Z triggers Undo and Ctrl+Y triggers Redo when the action is available.
Filter inputs and selects keep their usual keyboard behavior.
Deliveries without a recorded arrival stay
at the end in either order. The Export menu offers CSV, PDF and Excel for the
currently visible history and preserves its order. The files contain the
delivery code, origin, destination and recorded arrival in UTC. The Excel
workbook stores recorded arrivals as date-time cells. The arrival column is blank for
deliveries without a recorded time. The tab keeps the completed
delivery IDs and their recorded times for its authorized workspace. Reloading
restores the history after the server confirms the same workspace. Ending the
session clears the tab's progress, and a new workspace starts with the initial
scenario. Delivery endpoints remain read-only.

The bundled outlines use the simplified 1:50m
[Natural Earth Admin 0 countries data](https://www.naturalearthdata.com/downloads/50m-cultural-vectors/50m-admin-0-countries/)
(public domain, version 5.1.2). The stop coordinates use the Spain extract
from [GeoNames](https://www.geonames.org/export/) under
[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

### Two-visitor browser validation on 2026-12-11

Chromium ran over TLS 1.3 against both a disposable Compose stack and the
running local demo. Two separate browser contexts opened distinct workspaces.
Each visitor saw four simulated deliveries and retained the same delivery
references and statuses after a page reload.

When the first visitor ended their session, the dashboard disappeared and a
workspace request returned `401 Unauthorized`. The second visitor still
received `200 OK` with the same workspace and deliveries. A read-only
PostgreSQL query confirmed that both test sessions were revoked at the end.
The demo services stayed healthy, with network access confined to Docker.
The private containers retained their IDs, states, networks and port bindings.

### Delivery details browser validation on 2026-12-11

Two separate Chromium contexts ran over TLS 1.3 against both the disposable
Compose stack and the local demo. Each visitor selected a delivery from
their own workspace and saw its status and ordered stops after `200 OK`.
Both cross-workspace requests returned the same `404 Not Found` response
as a request for a missing delivery.

After the first visitor ended their session, the detail closed and its next
request returned `401 Unauthorized`. The second visitor could still open
their own delivery. A read-only PostgreSQL query confirmed both revocations
at the end. The demo services remained healthy with no host ports published.

### Delivery map browser validation on 2026-12-11

Two separate Chromium contexts trusted the local Edge certificate and
negotiated TLS 1.3 against the running demo. Each visitor clicked a delivery
in their own workspace and saw the Spain map, route and simulated vehicle
marker. The check covered desktop and mobile widths. It also covered the
vehicle at departure, in transit and at the destination. The browser made
no external map requests.

Both cross-workspace delivery requests returned the same `404 Not Found`
response as a missing delivery. When the first visitor ended their session,
the next detail request returned `401 Unauthorized` and the second visitor
could still open their own delivery. A read-only PostgreSQL query confirmed
two distinct workspaces and that both sessions were revoked at the end.

The update replaced only the demo Edge. The Edge, demo server and PostgreSQL
passed their health checks. No host ports were published. The other nine
containers retained their IDs, images, states, networks and port bindings.

### Simulated vehicle movement browser validation on 2026-12-11

Two independent Chromium contexts opened the running local demo over TLS 1.3
using the verified Edge certificate. Each visitor opened an in-transit
delivery in their own workspace and saw the marker move along its route.
The checks covered desktop and mobile, pause and resume, reduced motion,
and the stop at 100% progress. Planned and delivered markers stayed fixed.

Both visitors received the same `404 Not Found` response when requesting the
other visitor's delivery as when requesting a missing delivery. After the
first visitor ended their session, their map closed and the next detail
request returned `401 Unauthorized`. The second visitor's marker continued
to advance. A read-only PostgreSQL query confirmed two distinct workspaces
and revocation of both test sessions.

Only the demo Edge was recreated to mount the new frontend bundle read-only.
The Edge, demo server and PostgreSQL passed their health checks. No host
ports were published. The other nine containers retained their IDs, images,
states, networks and port bindings.

### Remaining distance and arrival browser validation on 2026-12-11

Two independent Chromium contexts opened the running local demo over TLS 1.3
using the verified Edge certificate. On desktop and mobile, each visitor
opened an in-transit delivery from their own workspace and saw the remaining
distance and estimated travel time decrease with the marker. Both values
held while paused and resumed with the marker. At arrival the map showed
`0 km` and `No destino` in Portuguese. Planned deliveries showed the full
distance and `Aguardando partida`.

Requests for the other visitor's delivery returned the same `404 Not Found`
as a missing delivery. After the first visitor ended their session, their
next detail request returned `401 Unauthorized` while the second visitor's
map continued to update. A read-only PostgreSQL query confirmed that both test
sessions used distinct workspaces and were revoked.

The update recreated only the demo Edge with the frontend bundle mounted
read-only. The Edge, demo server and PostgreSQL passed their health checks.
No host ports were published. The other nine containers retained their IDs,
images, states, networks and port bindings.

### Delivery completion browser validation on 2026-12-11

Two independent Chromium contexts opened the running local demo over TLS 1.3
on desktop and mobile. A delivery stayed in transit until the marker reached
the destination. At 100%, the detail and list showed `Entregue`, and the
overview moved one delivery from the in-transit total to the delivered total.
The other deliveries kept their statuses. The second visitor's selected
delivery stayed in transit until its own vehicle reached the destination.

Closing and reopening a completed route kept the marker at the destination.
In that build, reloading restored the initial scenario. Both cross-workspace
detail requests returned `404 Not Found`, and requests after logout returned
`401 Unauthorized`. A read-only PostgreSQL query confirmed that both test
sessions used distinct workspaces and were revoked.

The update recreated only the demo Edge with the new frontend mounted
read-only. The Edge, demo server and PostgreSQL stayed healthy. No host
ports were published. The other nine containers retained their IDs, images,
states, networks and port bindings.

### Completed deliveries after reload browser validation on 2026-12-11

Two independent Chromium contexts opened the local demo over TLS 1.3 on
desktop and mobile. Each visitor completed a different delivery and reloaded
their active session in the same tab. The list still marked that visitor's
delivery as `Entregue`, and the overview retained the updated totals.
Reopening its route showed the vehicle at the destination with 100% progress.
The second visitor's delivery stayed in transit when reloaded before arrival.

Ending a session cleared its saved completions. Starting a new session in
the same tab restored the initial scenario. Requests for another workspace's
delivery returned `404 Not Found`. The browser stored only the workspace ID
and completed delivery IDs. A read-only PostgreSQL query confirmed three
distinct workspaces and revocation of all three test sessions.

The update recreated only the demo Edge with the frontend mounted read-only.
The Edge, demo server and PostgreSQL stayed healthy. No host ports were
published. The other nine containers retained their IDs, images, states,
networks and port bindings.

### Completed delivery history browser validation on 2026-12-11

Two independent Chromium contexts opened the local demo over TLS 1.3 on
desktop and mobile. Each visitor saw only their own completed deliveries
and arrival times. The history showed the most recent arrival first and
formatted each recorded time in the browser's time zone. The initial
completed delivery showed `Horário de chegada não registrado` in Portuguese.

Reloading the same tab preserved each visitor's original arrival times.
A new session in that tab started with the initial scenario. Requests for
the other workspace's deliveries returned `404 Not Found`. The only write
requests created or ended demo sessions. A read-only PostgreSQL query
confirmed three distinct workspaces and revocation of all three test sessions.

The update recreated only the demo Edge with frontend bundle `aa2e6cec7c14`
mounted read-only. The Edge, demo server and PostgreSQL stayed healthy. No host
ports were published. The other nine containers retained their IDs, images,
states, networks and port bindings.

### Routes from delivery history browser validation on 2026-12-11

Two independent Chromium contexts opened the local demo over TLS 1.3 on
desktop and mobile. Each visitor used `Ver rota` in their own history and
saw the ordered stops, the vehicle at its destination and the original
arrival time in the browser's time zone. Reloading the same tab preserved
the time. A completed delivery without a recorded time still opened and
displayed `Horário de chegada não registrado`.

Requests for the other visitor's delivery returned `404 Not Found` in
both directions. Ending the first session kept the second visitor's route
open, and requests with the ended session returned `401 Unauthorized`.
A read-only PostgreSQL query confirmed three distinct workspaces and
revocation of all three test sessions.

The update recreated only the demo Edge with frontend bundle `e288d655e1ec`
mounted read-only. The Edge, demo server and PostgreSQL stayed healthy. No host
ports were published. The other nine containers retained their IDs, images,
states, networks and port bindings.

### Delivery history search browser validation on 2026-12-11

Two independent Chromium sessions opened the local demo over TLS 1.3 on
desktop and mobile. Each visitor searched by partial delivery code and by
destination city and found only completed deliveries in their own workspace.
Searching for the other visitor's delivery code returned an empty list. A new
session in the same tab did not find the previous session's delivery.

Both visitors opened the route and original arrival time from the search
results. Clearing the field restored the history. Typing a search sent no
requests to the API, and direct detail requests across workspaces returned
`404 Not Found` in both directions. A read-only PostgreSQL query confirmed
three distinct workspaces and revocation of all three test sessions.

The update recreated only the demo Edge with frontend bundle `5c46bc8c9fb3`
mounted read-only. The Edge, demo server and PostgreSQL stayed healthy. No host
ports were published. The other nine containers retained their IDs, images,
states, networks and port bindings.

### Delivery history arrival period browser validation on 2026-12-11

Two independent Chromium sessions opened the local demo over TLS 1.3 on
desktop and mobile. Both applied the same period and saw completed deliveries
only from their own workspace. Simulated arrivals with the same UTC date fell
on different local dates. The results included both boundary dates according
to the browser's time zone.

The check covered open-ended periods, validation of a reversed interval,
combining dates with text search and opening a route from the results.
Deliveries without a recorded arrival reappeared when the dates were cleared.
Filtering sent no API requests. Direct detail requests across workspaces returned
`404 Not Found` in both directions. A read-only PostgreSQL query confirmed
three distinct workspaces and revocation of all three test sessions.

The update recreated only the demo Edge with frontend bundle `d182830b431f`
mounted read-only. The Edge, demo server and PostgreSQL stayed healthy. No host
ports were published. The other nine containers retained their IDs, images,
states, networks and port bindings.

### Delivery history CSV browser validation on 2026-12-11

Two independent Chromium sessions downloaded CSV files from the local demo
over TLS 1.3 on desktop and mobile. Each file contained only the completed
deliveries visible to that visitor, with the delivery code, origin,
destination and recorded arrival in UTC. The browser checks covered the
text and arrival period filters separately and together.

The unfiltered file preserved the history order and left unrecorded arrival
times blank. The export button was disabled for empty results and invalid
periods. Exporting sent no API requests. Direct detail requests across
workspaces returned `404 Not Found` in both directions, and a new session
could not export the previous visitor's deliveries. A read-only PostgreSQL
query confirmed three distinct workspaces and revocation of all three test
sessions.

The update recreated only the demo Edge with frontend bundle `6dc900c2b7fc`
mounted read-only. The Edge, demo server and PostgreSQL stayed healthy. No host
ports were published. The other nine containers retained their IDs, images,
states, networks and port bindings.

### Delivery history PDF browser validation on 2026-12-11

Two independent Chromium sessions downloaded PDFs from the local demo over
TLS 1.3 on desktop and mobile. Each PDF contained only the completed deliveries
visible to that visitor. The browser checks verified the delivery code, origin,
destination and arrival time in UTC with the text and period filters applied
separately and together.

The full-history PDF preserved the visible row order and left unrecorded
arrival times blank. Rendering the downloaded A4 sample confirmed that the
columns aligned and accented text was legible. The export button was
disabled for empty results and invalid periods. PDF generation sent no API
requests. Cross-workspace detail requests returned `404 Not Found` in both
directions. A read-only PostgreSQL query confirmed three distinct workspaces
and revocation of all three test sessions.

The update recreated only the demo Edge with frontend bundle `0703de218cbd`
mounted read-only. The Edge, demo server and PostgreSQL stayed healthy. No host
ports were published. The other nine containers retained their IDs, images,
states, networks and port bindings.

### Delivery history Excel browser validation on 2026-12-11

Two independent Chromium sessions downloaded `.xlsx` workbooks from the local
demo over TLS 1.3 on desktop and mobile. Each workbook contained only the
completed deliveries visible to that visitor. The browser checks verified the
delivery code, origin, destination and native date-time values in UTC with the
text and arrival period filters applied separately and together.

The unfiltered workbook preserved the history order and left unrecorded
arrivals blank. Reopening and rendering the downloaded sample confirmed
readable headers, aligned columns and the UTC date-time format. The export
button was disabled for empty results and invalid periods. Exporting sent no
API requests. Cross-workspace detail requests returned `404 Not Found` in
both directions. A read-only PostgreSQL query confirmed three distinct
workspaces and revocation of all three test sessions.

The update recreated only the demo Edge with frontend bundle `4495690bde56`
mounted read-only. The Edge, demo server and PostgreSQL stayed healthy. No host
ports were published. The other nine containers retained their IDs, images,
states, networks and port bindings.

### Validação do menu Exportar no navegador em 11/12/2026

Duas sessões independentes do Chromium acessaram a demo local via TLS 1.3,
uma em modo desktop e outra em modo celular. Cada visitante concluiu uma
entrega e combinou a busca pelo código com o filtro por período de chegada.
Em cada sessão, buscar o código da entrega do outro visitante deixou o
histórico sem resultados e desativou o menu **Exportar**.

Cada visitante baixou um CSV, um PDF e um Excel (.xlsx) pelo mesmo menu. A
conferência dos seis arquivos confirmou que cada um continha uma única
entrega, da sessão que fez o download e dentro dos filtros aplicados. Foram
conferidos o código, a origem, o destino e o horário de chegada em UTC,
gravado como data e hora na planilha Excel.

O menu abriu por clique e teclado e fechou com Escape, Tab ou clique fora.
Os downloads foram gerados no navegador sem chamadas à API. O acesso ao
detalhe da entrega do outro visitante retornou `404` nos dois sentidos. Uma
terceira sessão começou sem o histórico dos visitantes anteriores. Uma
consulta de leitura no PostgreSQL confirmou três espaços distintos e a
revogação das três sessões de teste.

A atualização recriou somente o Edge da demo, com a versão `af85e24ff6de`
do frontend montada em modo somente leitura. O Edge, o servidor da demo e o
PostgreSQL ficaram saudáveis. Nenhuma porta foi publicada. Os outros nove
contêineres conservaram IDs, imagens, estados, redes e vínculos de portas.

### Validação da ordenação por chegada no navegador em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3, uma em modo desktop e outra em modo celular. Cada visitante
concluiu duas entregas em horários distintos. O histórico abriu com as mais
recentes primeiro e inverteu a ordem ao selecionar **Mais antigas primeiro**.
As entregas sem horário ficaram no fim nas duas ordens. Alterar a seleção em
uma sessão manteve a ordem escolhida na outra.

Cada visitante combinou a busca por código com o período de chegada e baixou
CSV, PDF e Excel (.xlsx) em cada ordem. Os doze arquivos foram conferidos.
Todos preservaram a ordem exibida e incluíram somente as duas entregas
filtradas da própria sessão.

Ordenar e exportar não geraram chamadas à API. A busca pelo código de uma
entrega da outra sessão ficou vazia, e o acesso direto ao detalhe retornou
`404` nos dois sentidos. Uma consulta de leitura ao PostgreSQL confirmou
dois espaços distintos e a revogação das duas sessões de teste.

A atualização recriou somente o Edge da demo, com o build `f61e7661737d`
montado em modo somente leitura. O Edge, o servidor da demo e o PostgreSQL
ficaram saudáveis. Nenhuma porta foi publicada. Os outros nove contêineres
conservaram IDs, imagens, estados, redes e vínculos de portas.

### Validação da contagem do histórico no navegador em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3, uma em modo desktop e outra em modo celular. Depois de
concluírem novas entregas, o histórico sem filtros mostrou três entregas
para o primeiro visitante e duas para o segundo. Com o mesmo período
selecionado, os totais ficaram em dois e um. Ao escolher outro período, a
contagem ficou em um para o primeiro visitante e zero para o segundo.

As contagens corresponderam às linhas visíveis ao buscar pelo código ou pela
cidade de destino, combinar a busca com o período e limpar os filtros.
Um período inválido exibiu a mensagem de erro. Buscar pelo código de uma
entrega da outra sessão mostrou zero, e o acesso direto a seu detalhe
retornou `404` nos dois sentidos. Filtrar não gerou chamadas à API. Uma
consulta de leitura ao PostgreSQL confirmou dois espaços distintos e a
revogação das duas sessões de teste.

A atualização recriou somente o Edge da demo, com o build `89ea16ba5205`
montado em modo somente leitura. O Edge, o servidor da demo e o PostgreSQL
ficaram saudáveis. Nenhuma porta foi publicada. Os outros nove contêineres
conservaram IDs, imagens, estados, redes e vínculos de portas.

### Validação do botão Limpar filtros no navegador em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3. Cada visitante aplicou uma busca por código e um período em seu
histórico. O primeiro acionou **Limpar filtros** pelo teclado no desktop.
O botão limpou a busca e as duas datas, restaurou a lista e a contagem
daquela sessão e devolveu o foco à busca. O segundo visitante manteve seus
filtros e resultados até acionar o botão por toque no celular.

O teste também cobriu a busca sem datas, o período sem busca e um período
inválido. O botão ficou desativado com os três campos vazios. A ordenação
escolhida foi preservada, e a limpeza não gerou chamadas à API. O acesso
direto ao detalhe de uma entrega da outra sessão retornou `404` nos dois
sentidos. Uma consulta de leitura ao PostgreSQL confirmou dois espaços
distintos e a revogação das duas sessões de teste.

A atualização recriou somente o Edge da demo, com o build `b63261fcb1be`
montado em modo somente leitura. O Edge, o servidor da demo e o PostgreSQL
ficaram saudáveis. Nenhuma porta foi publicada. Os outros nove contêineres
conservaram IDs, imagens, estados, redes e vínculos de portas.

### Validação da persistência dos filtros no navegador em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3, uma em modo desktop e outra em modo celular. Cada visitante
configurou sua busca, seu período de chegada e sua ordenação. Ao recarregar,
cada sessão retomou o mesmo espaço de trabalho e mostrou seus próprios
campos, resultados filtrados e ordem.

A limpeza do período preservou a busca e a ordenação após recarregar. A
limpeza conjunta manteve a busca e as duas datas vazias, com a ordenação
escolhida. Buscar pelo código de uma entrega da outra sessão continuou
retornando zero, e o acesso direto ao detalhe retornou `404` nos dois
sentidos.

Encerrar a primeira sessão apagou as preferências daquela aba. Uma nova
sessão na mesma aba começou com busca e datas vazias e as entregas mais
recentes primeiro. O outro visitante manteve suas preferências e resultados.
Uma consulta de leitura ao PostgreSQL confirmou três espaços distintos e a
revogação das três sessões de teste.

A atualização recriou somente o Edge da demo, com o build `0bc7222a3c50`
montado em modo somente leitura. O Edge, o servidor da demo e o PostgreSQL
ficaram saudáveis. Nenhuma porta foi publicada. Os outros nove contêineres
conservaram IDs, imagens, estados, redes e vínculos de portas.

### Validação dos atalhos de período no navegador em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3. Os visitantes testaram **Hoje**, **Últimos 7 dias** e **Últimos
30 dias** pelo teclado no desktop e por toque no celular.

As datas seguiram o fuso do navegador e incluíram o dia de hoje em todos
os intervalos. O teste conferiu a virada de mês, a diferença entre a data
local e UTC e as entregas no primeiro dia dos intervalos de 7 e 30 dias.
As entregas imediatamente anteriores a esses limites ficaram fora da lista.

Cada atalho preservou a busca e a ordenação e filtrou somente as entregas
da própria sessão. Alterar o período de um visitante manteve as datas e os
resultados do outro. O período escolhido persistiu após recarregar. A
aplicação dos atalhos não gerou chamadas à API. Uma consulta de leitura ao
PostgreSQL confirmou dois espaços distintos e a revogação das duas sessões
de teste.

A atualização recriou somente o Edge da demo, com o build `01fcb72a0632`
montado em modo somente leitura. O Edge, o servidor da demo e o PostgreSQL
ficaram saudáveis. Nenhuma porta foi publicada. Os outros nove contêineres
conservaram IDs, imagens, estados, redes e vínculos de portas.

### Validação do destaque do atalho ativo no navegador em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3. Os visitantes alternaram entre **Hoje**, **Últimos 7 dias** e
**Últimos 30 dias**, usando teclado no desktop e toque no celular. Em cada
sessão, o atalho correspondente às duas datas ganhou um fundo distinto e
ficou marcado como pressionado por meio de `aria-pressed`. A seleção e os
resultados de um visitante foram preservados enquanto o outro alterava o
próprio período.

Editar as datas para um intervalo personalizado ou limpar o período removeu
o destaque. Preencher manualmente as datas de um atalho voltou a destacá-lo.
Ao recarregar na mesma sessão, o período foi restaurado e o botão
correspondente voltou a aparecer em destaque. Uma consulta de leitura ao
PostgreSQL confirmou dois espaços distintos e a revogação das duas sessões
de teste.

A atualização recriou somente o Edge da demo, com o build `b9dc81cda0db`
montado em modo somente leitura. O Edge, o servidor da demo e o PostgreSQL
ficaram saudáveis. Nenhuma porta foi publicada. Os outros nove contêineres
conservaram IDs, imagens, estados, redes e vínculos de portas.

### Validação do resumo do período no navegador em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3, uma em modo desktop e outra em modo celular. O resumo
**Período aplicado** mostrou o nome e as datas de cada um dos três atalhos.
Também foram conferidos os casos de uma única data, intervalo
personalizado completo, apenas data inicial, apenas data final e filtro de
período vazio.

Um intervalo válido com zero entregas manteve seu resumo. Um intervalo
inválido exibiu a mensagem de erro no lugar do resumo. Alterar o período em
uma sessão preservou o resumo e os resultados do outro visitante. Ao
recarregar, os dois mantiveram seus próprios períodos e resultados. Uma
consulta de leitura ao PostgreSQL confirmou dois espaços distintos e a
revogação das duas sessões de teste.

A atualização recriou somente o Edge da demo, com o build `bdbb4906e65d`
montado em modo somente leitura. O Edge, o servidor da demo e o PostgreSQL
ficaram saudáveis. Nenhuma porta foi publicada. Os outros nove contêineres
conservaram IDs, imagens, estados, redes e vínculos de portas.

### Validação do resumo de busca, período e ordenação no navegador em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3, uma em modo desktop e outra em modo celular. Os visitantes
usaram buscas diferentes. O primeiro escolheu **Últimos 7 dias** e as
chegadas mais antigas primeiro. O segundo usou um período personalizado e
as chegadas mais recentes primeiro. Cada resumo exibiu apenas a busca, o
período e a ordem da própria sessão, inclusive após recarregar.

O teste cobriu busca vazia, quebra de linha de uma busca longa no celular,
período inválido e filtros com zero resultados. Ao acionar **Limpar filtros**,
o resumo da primeira sessão mostrou a busca e o período vazios, preservou
a ordenação escolhida e manteve o resumo da outra sessão intacto. Alterar
a busca, o período ou a ordem não gerou chamadas à API. Uma consulta de
leitura ao PostgreSQL confirmou dois espaços distintos e a revogação das
duas sessões de teste.

A atualização recriou somente o Edge da demo, com o build `e7ad6a5da2e0`
montado em modo somente leitura. O Edge, o servidor da demo e o PostgreSQL
ficaram saudáveis. Nenhuma porta foi publicada. Os outros nove contêineres
conservaram IDs, imagens, estados, redes e vínculos de portas.

### Validação da contagem no resumo do histórico em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3, uma em modo desktop e outra em modo celular. Os visitantes
usaram buscas, períodos e ordenações diferentes. A linha **Resultados** do
resumo mostrou duas entregas para o primeiro visitante e uma para o segundo.
Os totais corresponderam às entregas visíveis e foram restaurados quando
cada visitante recarregou a página na mesma sessão.

Uma busca sem correspondência mostrou zero entregas. Limpar os filtros
restaurou três entregas para o primeiro visitante e manteve a contagem do
segundo. Um período inválido exibiu a mensagem de erro no lugar do total.
Alterar a busca, o período ou a ordem não gerou chamadas à API. Uma consulta
de leitura ao PostgreSQL confirmou dois espaços distintos e a revogação
das duas sessões de teste.

A atualização recriou somente o Edge da demo, com o build `6e48f87aa10b`
montado em modo somente leitura. O Edge, o servidor da demo e o PostgreSQL
ficaram saudáveis. Nenhuma porta foi publicada. Os outros nove contêineres
conservaram IDs, imagens, estados, redes e vínculos de portas.

### Validação do painel recolhível de filtros no navegador em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3. Os visitantes aplicaram filtros diferentes, obtendo duas
entregas no desktop e uma no celular. Ambos recolheram e expandiram o próprio
painel, usando teclado no desktop e toque no celular.

Com os controles recolhidos, permaneceram visíveis a busca, o período, a
ordenação e a contagem no resumo, além da lista filtrada. A exportação
continuou disponível e a tecla Tab avançou para **Exportar**. Ao reabrir o
painel, os campos conservaram os valores anteriores. A abertura do painel,
os filtros e os resultados da outra sessão permaneceram intactos.

Recolher ou expandir os filtros não acionou a API. Uma consulta de leitura
ao PostgreSQL confirmou dois espaços distintos e a revogação das duas
sessões de teste. A atualização recriou somente o Edge da demo, com o build
`63e497b3987c` montado em modo somente leitura. O Edge, o servidor da demo
e o PostgreSQL ficaram saudáveis. Nenhuma porta foi publicada. Os outros
nove contêineres conservaram IDs, imagens, estados, redes e vínculos de
portas.

### Validação da persistência do painel de filtros no navegador em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3, uma em modo desktop e outra em modo celular. Com filtros
diferentes, os visitantes deixaram um painel recolhido e o outro expandido.
Após recarregar, cada sessão manteve seu estado. Eles inverteram os estados
e repetiram o teste com o mesmo resultado.

Com o painel recolhido, o resumo e a lista filtrada permaneceram visíveis.
Ao expandir os controles, cada visitante encontrou a busca, as datas e a
ordenação da própria sessão. Encerrar uma sessão com o painel recolhido e
iniciar outra na mesma aba abriu o painel expandido, com os filtros padrão.

Uma consulta de leitura ao PostgreSQL confirmou três espaços distintos e
a revogação das três sessões de teste. A atualização recriou somente o
Edge da demo, com o build `86e5be9dfb8f` montado em modo somente leitura.
O Edge, o servidor da demo e o PostgreSQL ficaram saudáveis. Nenhuma porta
foi publicada. Os outros nove contêineres conservaram IDs, imagens,
estados, redes e vínculos de portas.

### Validação de Limpar filtros pelo resumo no navegador em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3. Os visitantes aplicaram filtros diferentes e recolheram os
painéis. Cada um acionou **Limpar filtros** pelo resumo, usando teclado no
desktop e toque no celular. A ação apagou a busca e as duas datas e
preservou a ordenação e o estado recolhido.

O resumo e a lista atualizaram apenas na sessão que acionou o botão. O outro
visitante manteve sua busca, seu período, sua ordenação e sua contagem.
Após recarregar, os painéis continuaram recolhidos e, ao expandi-los, os
campos estavam vazios. A limpeza não gerou chamadas à API.

Uma consulta de leitura ao PostgreSQL confirmou dois espaços distintos e a
revogação das duas sessões de teste. A atualização recriou somente o Edge
da demo, com o build `03bd015dc775` montado em modo somente leitura. O Edge,
o servidor da demo e o PostgreSQL ficaram saudáveis. Nenhuma porta foi
publicada. Os outros nove contêineres conservaram IDs, imagens, estados,
redes e vínculos de portas.

### Validação de Limpar busca e Limpar período no navegador em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3. Com os painéis recolhidos, um visitante acionou **Limpar busca**
pelo teclado no desktop. O resumo manteve as datas e a lista passou a
mostrar duas entregas. O outro acionou **Limpar período** por toque no
celular. O resumo manteve a busca e a lista passou a mostrar três entregas.

Cada ação atualizou apenas a sessão que a acionou. A ordenação e o painel
recolhido foram preservados. Após recarregar, cada visitante manteve o
filtro que havia preservado. Cada botão ficou desativado com seu filtro
vazio, e limpar a busca ou o período não gerou chamadas à API.

Uma consulta de leitura ao PostgreSQL confirmou dois espaços distintos e a
revogação das duas sessões de teste. A atualização recriou somente o Edge
da demo, com o build `40ab0194a842` montado em modo somente leitura. O Edge,
o servidor da demo e o PostgreSQL ficaram saudáveis. Nenhuma porta foi
publicada. Os outros nove contêineres conservaram IDs, imagens, estados,
redes e vínculos de portas.

### Validação de Restaurar ordenação padrão no navegador em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3. Os visitantes aplicaram buscas e períodos diferentes,
escolheram **Mais antigas primeiro** e recolheram os painéis. Cada um
acionou **Restaurar ordenação padrão** pelo resumo, usando teclado no
desktop e toque no celular.

Só a sessão que acionou o botão voltou para **Mais recentes primeiro**.
A lista mudou de ordem e manteve a busca, o período e a contagem. Após
recarregar, cada sessão manteve a ordem padrão e o painel recolhido.
O botão ficou desativado enquanto a ordem padrão estava em uso. Restaurar
a ordenação não gerou chamadas à API.

Uma consulta de leitura ao PostgreSQL confirmou dois espaços distintos e a
revogação das duas sessões de teste. A atualização recriou somente o Edge
da demo, com o build `7713245b917d` montado em modo somente leitura. O Edge,
o servidor da demo e o PostgreSQL ficaram saudáveis. Nenhuma porta foi
publicada. Os outros nove contêineres conservaram IDs, imagens, estados,
redes e vínculos de portas.

### Validação de Restaurar filtros padrão no navegador em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3. Os visitantes aplicaram buscas e períodos diferentes,
escolheram **Mais antigas primeiro** e recolheram os painéis. O primeiro
acionou **Restaurar filtros padrão** pelo teclado no desktop, e o segundo,
por toque no celular.

Em cada sessão, um único acionamento limpou a busca e as duas datas e
restaurou **Mais recentes primeiro**. A lista voltou de duas entregas
filtradas para três entregas na ordem padrão. O outro visitante manteve
seus filtros, sua ordem e seus resultados até acionar o próprio botão.
Após recarregar, os valores padrão e os painéis recolhidos foram
preservados. O botão ficou desativado com os padrões em uso, e a
restauração não gerou chamadas à API.

Uma consulta de leitura ao PostgreSQL confirmou dois espaços distintos e a
revogação das duas sessões de teste. A atualização recriou somente o Edge
da demo, com o build `30d80180c911` montado em modo somente leitura. O Edge,
o servidor da demo e o PostgreSQL ficaram saudáveis. Nenhuma porta foi
publicada. Os outros nove contêineres conservaram IDs, imagens, estados,
redes e vínculos de portas.

### Validação de Desfazer a restauração dos filtros no navegador em 12/12/2026

Duas sessões independentes do Chromium acessaram o Edge HTTPS da demo local
via TLS 1.3. Com buscas e períodos diferentes e os painéis recolhidos,
ambos os visitantes acionaram **Restaurar filtros padrão**. O foco passou
para **Desfazer**, acionado pelo teclado no desktop e por toque no celular.

Cada visitante recuperou a própria busca, as datas, a ordenação e a lista
filtrada. Desfazer em uma sessão preservou a restauração pendente na outra.
Os painéis continuaram recolhidos, e os valores recuperados persistiram
após recarregar. A opção saiu do resumo após ser usada ou quando o visitante
editou um filtro. Restaurar e desfazer não geraram chamadas à API.

Uma consulta de leitura ao PostgreSQL confirmou dois espaços distintos e a
revogação das duas sessões de teste. A atualização recriou somente o Edge
da demo, com o build `214a79982a02` montado em modo somente leitura. O Edge,
o servidor da demo e o PostgreSQL ficaram saudáveis. Nenhuma porta foi
publicada. Os outros nove contêineres conservaram IDs, imagens, estados,
redes e vínculos de portas.

### Validação da persistência do botão Desfazer no navegador em 13/12/2026

Dois visitantes usaram contextos independentes do Chromium pelo Edge HTTPS
da demo local, com TLS 1.3. Com os painéis recolhidos, ambos acionaram
**Restaurar filtros padrão** e recarregaram a página na mesma sessão.
O botão **Desfazer** continuou disponível sem receber foco na recarga.

Pelo teclado no desktop e por toque no celular, cada visitante recuperou
a própria busca, o período, a ordenação e os resultados. Desfazer em uma
sessão preservou a ação pendente na outra, e os painéis continuaram
recolhidos. Usar **Desfazer** ou editar um filtro fez a opção desaparecer
mesmo após nova recarga. Encerrar a sessão removeu a ação ainda pendente.
Restaurar e desfazer não fizeram chamadas à API.

A demo local serviu o build `6581a440c67b` em modo somente leitura. O Edge,
o servidor da demo e o PostgreSQL ficaram saudáveis. Uma consulta de
leitura ao PostgreSQL confirmou dois espaços distintos e a revogação das
duas sessões de teste. Nenhuma porta foi publicada, e os outros nove
contêineres conservaram IDs, imagens, estados, redes e vínculos de portas.

### Validação do botão Refazer no navegador em 13/12/2026

Dois visitantes usaram contextos independentes do Chromium pelo Edge HTTPS
da demo local com TLS 1.3. Com filtros diferentes e os painéis recolhidos,
ambos restauraram os padrões e acionaram **Desfazer**. O botão **Refazer**
apareceu no resumo e continuou disponível ao recarregar na mesma sessão.

Pelo teclado no desktop e por toque no celular, cada visitante usou
**Refazer** para limpar a própria busca e o próprio período e voltar à ordem
das chegadas mais recentes primeiro. O painel continuou recolhido. A outra
sessão manteve seus filtros e a opção **Refazer** até o próprio visitante
acioná-la. **Desfazer** voltou a ficar disponível depois de **Refazer**.
Editar um filtro ou encerrar a sessão removeu a ação pendente. As ações de
restaurar, desfazer e refazer não fizeram chamadas à API.

A demo local serviu o build `048770fcaa6b` em modo somente leitura. O Edge,
o servidor da demo e o PostgreSQL ficaram saudáveis. Uma consulta de
leitura ao PostgreSQL confirmou dois espaços distintos e a revogação das
duas sessões de teste. Nenhuma porta foi publicada, e os outros nove
contêineres conservaram IDs, imagens, estados, redes e vínculos de portas.

### Validação dos atalhos Ctrl+Z e Ctrl+Y no navegador em 13/12/2026

Dois visitantes usaram contextos independentes do Chromium pelo Edge HTTPS
da demo local com TLS 1.3. Com o painel recolhido e o foco no histórico,
**Ctrl+Z** recuperou a busca, o período e a ordenação anteriores de cada
visitante. **Ctrl+Y** reaplicou os filtros padrão da própria sessão. A
outra sessão conservou seus filtros e a ação disponível.

Os atalhos funcionaram após recarregar a página na mesma sessão quando havia
uma ação pendente. O botão exibiu o atalho disponível e recebeu o foco após
cada ação. No campo de busca, as teclas preservaram a edição de texto.
Pressionar **Ctrl+Z** fora do histórico manteve os filtros, e as ações
do histórico não fizeram chamadas à API.

A demo local serviu o build `447dc865e080` em modo somente leitura. O Edge,
o servidor da demo e o PostgreSQL ficaram saudáveis. Uma consulta de
leitura ao PostgreSQL confirmou dois espaços distintos e a revogação das
duas sessões de teste. Nenhuma porta foi publicada, e os outros nove
contêineres conservaram IDs, imagens, estados, redes e vínculos de portas.

## Implementation boundaries

The demo generates its current operational data on demand. Public access
and persisted operational data remain future work.

Before public availability, implement and validate:

- Dedicated demo runtime and database configuration.
- Abuse protection and admission rate limiting.
- Workspace-scoped operational persistence and authorization.
- Secure browser delivery of temporary credentials.
- Workspace provisioning, cleanup and resource quotas.
- Gateway routing and rejection of cross-environment credentials.
- End-to-end visitor isolation tests.
- Premium dashboard and functional operational modules.
- Simulated GPS tracking on real geographic routes.

The active-session limit controls credential admission only. It does
not yet limit retained historical rows or allocated workspace resources.

The standard institutional build keeps the demonstration page informational.
The isolated HTTPS build enables the visitor session controls.
