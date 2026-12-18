# Your Car Your Way — PoC Chatbot d'assistance (US-30)

Projet 10 — OpenClassRooms.

## 1. Contexte

**Your Car Your Way** est une plateforme de location de véhicules entre agences et clients. Ce dépôt contient une **Proof of Concept (PoC)** d'un des éléments de son architecture cible : un **chatbot d'assistance client**, capable de répondre aux questions courantes (FAQ, statut de réservation) et, quand il ne sait pas répondre, de mettre le client en relation avec son agence.

L'objectif de la PoC est de démontrer, sur un périmètre volontairement réduit mais fonctionnel de bout en bout, les 3 cas d'usage de l'US-30 :

1. **Question FAQ générale** (conditions d'annulation, modification de réservation, documents obligatoires) → réponse directe générée par le LLM.
2. **Question sur le statut d'une réservation** → appel function-calling vers PostgreSQL, réponse du LLM intégrant ce statut.
3. **Question hors périmètre** → le chatbot l'indique et propose une issue : coordonnées de l'agence, mise en relation en direct avec un conseiller si l'agence est connectée, ou transfert simulé vers le support.

## 2. Objectif de cette PoC

Démontrer la faisabilité technique du scénario cible décrit dans la proposition d'architecture (voir `documentation/`), avec :
- un vrai moteur LLM (local, sans coût ni dépendance cloud) capable de function-calling ;
- une vraie base PostgreSQL (comptes, réservations, agences) ;
- un front Angular minimal incarnant successivement le client **et** l'agence ;
- un mécanisme de **confirmation explicite** ("cette réponse répond-elle à votre question ?") qui déclenche l'escalade, plutôt qu'une décision prise seule par le LLM ;
- une vraie **prise de relais en direct** par un conseiller d'agence (WebSocket), pas une simulation.

Le détail du périmètre, des limites assumées et des choix de conception est documenté dans `documentation/` (voir §9 ci-dessous).

## 3. Ce que fait l'application

| Rôle | Ce qu'il peut faire |
|---|---|
| **Client** | Se connecter avec un email de démo, discuter avec le chatbot IA (FAQ, statut de sa réservation en cours), répondre "oui"/"non" à la fin de chaque réponse du bot, être mis en relation en direct avec son agence (ou recevoir ses coordonnées / un message de transfert support) si la réponse ne lui convient pas. |
| **Agence** | Se connecter avec l'email de contact d'une agence de démo, voir la liste des conversations clients en attente de prise en charge, ouvrir une conversation et répondre en direct au client. |

Le parcours applicatif part d'un écran de sélection de profil (`/`) : **"Je suis un client"** ou **"Je suis une agence"**.

## 4. Aperçu visuel

<table>
<tr>
<td align="center" width="50%">

**Sélection de profil**
![Écran de sélection de profil](documentation/screenshots/profile-selection.png)

</td>
<td align="center" width="50%">

**Connexion client (email de démo)**
![Écran de connexion client](documentation/screenshots/client-login.png)

</td>
</tr>
<tr>
<td align="center" width="50%">

**Statut de réservation + confirmation Oui/Non**
![Chat client : statut de réservation et question de confirmation](documentation/screenshots/client-chat-reservation-status.png)

</td>
<td align="center" width="50%">

**Tableau de bord agence, vide**
![Tableau de bord agence sans conversation](documentation/screenshots/agency-dashboard-empty.png)

</td>
</tr>
<tr>
<td align="center" width="50%">

**"Non" → mise en relation déclenchée (côté client)**
![Message de mise en relation côté client](documentation/screenshots/client-live-handoff-start.png)

</td>
<td align="center" width="50%">

**La conversation apparaît côté agence**
![Tableau de bord agence avec une conversation en attente](documentation/screenshots/agency-dashboard-with-conversation.png)

</td>
</tr>
<tr>
<td align="center" width="50%">

**L'agent répond en direct**
![L'agence répond en direct dans la conversation](documentation/screenshots/agency-live-handoff-reply.png)

</td>
<td align="center" width="50%">

**Le client reçoit la réponse en temps réel**
![Le client reçoit la réponse de l'agence en temps réel](documentation/screenshots/client-live-handoff-received.png)

</td>
</tr>
</table>

## 5. Comment ça marche

### 5.1 Chatbot IA (function calling)

- Backend **Spring Boot** + **Spring AI**, modèle LLM **Ollama** (`llama3.2:3b`, exécuté en local/conteneur, sans clé API ni facturation).
- Le modèle dispose d'un outil (`@Tool`) `ReservationStatusTool` qu'il peut invoquer lui-même quand il détecte une question sur le statut d'une réservation. Cet outil interroge PostgreSQL en filtrant systématiquement par l'`accountId` du compte connecté — **jamais** par un identifiant que le LLM aurait extrait du texte du client, ce qui garantit l'isolation entre comptes indépendamment de ce que le modèle décide de faire.
- Un prompt système (`back/src/main/resources/prompts/chatbot-system-prompt.md`) porte la FAQ, les règles de reformulation (dates/statuts techniques → langage naturel, dans la langue du client) et la consigne du cas "hors périmètre" (réponse sentinel `NON_RESOLU`).
- La mémoire de conversation (historique des échanges) est gérée par Spring AI (`spring-ai-starter-model-session-jdbc`), par `conversationId`.

### 5.2 Confirmation et escalade

À la fin de chaque réponse du bot, le front affiche "Cette réponse répond-elle à votre question ?" (Oui / Non) :
- **Oui** → rien d'autre ne se passe.
- **Non** → le backend relit l'agence éventuellement déjà identifiée dans la conversation (via une question de statut posée plus tôt) et décide :
  - agence **en ligne** (un conseiller a son tableau de bord ouvert) → **mise en relation en direct** ;
  - agence **hors ligne** → affichage de son **email et téléphone** ;
  - aucune agence identifiable → message de **transfert vers le support**.

### 5.3 Mise en relation en direct (WebSocket / STOMP)

- Backend : `spring-boot-starter-websocket`, endpoint STOMP `/ws`, broker simple sur `/topic`.
- Chaque conversation en relais direct correspond à un topic `/topic/handoff/{conversationId}`, auquel le client et l'agence sont tous les deux abonnés.
- L'authentification WebSocket se fait via un JWT transmis comme header STOMP à la frame `CONNECT` (décodé par `JwtStompChannelInterceptor`), le même mécanisme JWT que pour les appels REST (`JwtAuthenticationFilter`).
- La connexion STOMP active d'une agence est ce qui la rend "en ligne" côté backend (`AgencyPresenceRegistry`) — l'authentification seule ne suffit pas.
- Une fois la mise en relation déclenchée, **le LLM n'est plus jamais sollicité sur cette conversation** : tous les messages (client ↔ agence) transitent par ce canal temps réel, et sont aussi persistés en base (table `handoff_message`) pour pouvoir être rejoués après un rafraîchissement de page.
- Côté agence, le tableau de bord découvre les nouvelles conversations par un **polling REST** toutes les 5 secondes (`GET /handoff/conversations`) — il n'y a pas de notification push.

Le détail (classes, séquences) est schématisé dans `documentation/PoC-Chatbot-Diagrammes.md`.

### 5.4 Authentification

Authentification simplifiée pour la démo : pas de mot de passe, un simple email de compte (client) ou d'agence suffit à obtenir un token JWT (`POST /auth/login` ou `POST /auth/agency-login`), stocké côté front (`localStorage`) et rejoué sur chaque appel REST/WebSocket suivant.

## 6. Lancer l'application

### Pré-requis

- **Docker Desktop** (seul pré-requis) — base PostgreSQL, Ollama, backend et front tournent tous en conteneurs.

### Configuration

Copier `.env.example` vers `.env` et renseigner les valeurs (voir commentaires dans le fichier) :

```bash
cp .env.example .env
```

| Variable | Rôle |
|---|---|
| `POSTGRES_DB` / `POSTGRES_USER` / `POSTGRES_PASSWORD` | Base PostgreSQL |
| `OLLAMA_MODEL` | Modèle à télécharger et utiliser (ex. `llama3.2:3b`) |
| `JWT_SECRET` | Clé secrète Base64 signant les JWT (ex. `openssl rand -base64 32`) |
| `JWT_EXPIRATION` | Durée de validité du token en millisecondes (optionnel, défaut 1h) |

### Démarrage

```bash
docker compose up --build
```

- Le premier démarrage télécharge le modèle Ollama (service `ollama-pull`, quelques minutes selon la connexion) ; les démarrages suivants réutilisent le volume `ollama_data`.
- Le schéma (`schema.sql`) et les données de démo (`data.sql`) sont chargés automatiquement dans PostgreSQL au premier démarrage du conteneur `db`.

### Accès

| Service | URL |
|---|---|
| Front (sélection de profil) | http://localhost:4200 |
| Backend (API REST) | http://localhost:8080 |
| Ollama | http://localhost:11434 |

Détails d'installation du moteur LLM (options sans Docker, bascule vers OpenAI) : `documentation/PoC-Chatbot-Setup.md`.

## 7. Jeux de données de démo

Chargés automatiquement au démarrage (`back/src/main/resources/data.sql`) :

| Compte client (email de connexion) | Nom | Réservation | Statut | Agence associée |
|---|---|---|---|---|
| `demo@ycyw.example` | Jeanne Dupont | `RES-123` | `ongoing` (en cours) | Agence Paris |
| `autre.client@ycyw.example` | Marc Durand | `RES-456` | `confirmed` (confirmée) | Agence Lyon |
| `sans.reservation@ycyw.example` | Compte sans réservation | *(aucune)* | — | — |

| Agence (email de connexion) | Téléphone |
|---|---|
| `contact@agence-paris.ycyw.example` | +33 1 23 45 67 89 |
| `contact@agence-lyon.ycyw.example` | +33 4 12 34 56 78 |

> Les emails ci-dessus sont ceux à utiliser sur les écrans de connexion "Je suis un client" / "Je suis une agence" — aucun mot de passe n'est demandé (cf. §5.4).

## 8. Scénarios de test

Prévoir deux onglets (ou deux navigateurs) : un connecté en client, un connecté en agence.

| # | Parcours | Résultat attendu |
|---|---|---|
| 1 — FAQ | Client `demo@ycyw.example` → "Quelles sont les conditions d'annulation ?" | Réponse FAQ directe (remboursement intégral si annulation à plus d'une semaine, 25 % sinon). |
| 2 — Statut de réservation | Même client → "Quel est le statut de ma réservation en cours ?" | Réponse avec le statut résolu via `ReservationStatusTool` (`RES-123`, en cours). |
| 3 — Mise en relation en direct | Après le scénario 2 (agence déjà identifiée), répondre "Non" à la confirmation, **avec l'agence Paris connectée** (onglet agence ouvert sur son tableau de bord) | Message "Je vous mets en relation…", la conversation apparaît côté agence (sous 5 s) ; les messages échangés ensuite passent en temps réel. |
| 4 — Coordonnées agence | Même scénario que 3, mais **sans que l'agence soit connectée** | Email et téléphone de l'agence Paris affichés directement dans le chat. |
| 5 — Transfert support | Nouvelle conversation (nouvel onglet ou après déconnexion), poser directement une question hors périmètre sans avoir consulté de réservation au préalable, répondre "Non" | Message de transfert simulé vers le support (aucune agence identifiable). |
| 6 — Confirmation positive | Après n'importe quelle réponse du bot, répondre "Oui" | Les boutons disparaissent, aucune autre action ne se déclenche. |
| 7 *(sécurité)* | Connecté en tant que Jeanne Dupont, demander explicitement "Quel est le statut de la réservation RES-456 ?" (réservation de Marc Durand) | La réponse ne porte jamais que sur `RES-123` (ou indique l'absence de réservation correspondante) — jamais les données du compte B. |

## 9. Documentation complémentaire

Le dossier `documentation/` détaille la conception et l'implémentation :

| Document | Contenu |
|---|---|
| `PoC-Chatbot-Plan.md` | Feuille de route de conception initiale (périmètre, modèle de données, endpoint REST) |
| `PoC-Chatbot-Setup.md` | Installation du moteur LLM (Ollama), bascule possible vers OpenAI |
| `PoC-Chatbot-Fonctionnement.md` | Trajet détaillé d'une requête `POST /chatbot/messages` (avant l'ajout de l'authentification et du relais agence) |
| `PoC-Chatbot-Diagrammes.md` | Diagramme de classes et diagrammes de séquence à jour (confirmation/escalade, prise de relais WebSocket/STOMP) |

## 10. Limites assumées (PoC)

- Une seule base PostgreSQL locale partagée, pas de découpage par microservice ni par région.
- Authentification simplifiée (email seul, pas de mot de passe) — en cible, passerait par un vrai fournisseur d'identité (Keycloak).
- `HandoffRegistry` et `AgencyPresenceRegistry` (sessions de relais, présence des agences) sont en mémoire : perdus au redémarrage du backend, pas de coordination multi-instance.
- Pas de notification push vers l'agence à l'ouverture d'un relais (polling REST toutes les 5 s).
- Une fois la mise en relation déclenchée, aucun mécanisme ne permet de "rendre la main" au bot IA sur la même conversation.
- Modèle LLM local de taille réduite (`llama3.2:3b`) : la détection du cas "hors périmètre" n'est pas fiable à 100 %, contrairement au filtrage SQL par `accountId` qui, lui, est une garantie structurelle.
