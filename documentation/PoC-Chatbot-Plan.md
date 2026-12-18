# Plan de réalisation de la PoC du chatbot d'assistance (US-30)

Ce document est la feuille de route initiale pour construire une PoC du chatbot d'assistance (US-30), conforme au diagramme de séquence du §10 de la `Proposition-architecture.md` : un backend Spring AI adossé à une vraie base **PostgreSQL**, et un **front Angular minimal** simulant un client qui dialogue avec le chatbot. L'installation et la configuration du moteur LLM local (Ollama + Spring AI) sont déjà couvertes par `PoC-Chatbot-Setup.md` et ne sont pas répétées ici.

> **Mise à jour** : la PoC est allée au-delà de ce plan initial (authentification JWT, confirmation explicite de l'utilisateur avant escalade, mise en relation en direct par WebSocket/STOMP avec un tableau de bord agence). Les sections ci-dessous ont été mises à jour pour refléter l'état actuel ; le comportement de référence à jour reste `PoC-Chatbot-Fonctionnement.md` et `PoC-Chatbot-Diagrammes.md`, ce document garde surtout une valeur de feuille de route historique.

## 1. Objectif et périmètre

La PoC doit démontrer, via une interface de chat utilisable à la souris/clavier, les 3 cas d'usage de l'US-30 :

1. **Question FAQ générale** (ex. conditions d'annulation, documents obligatoires US-24) → réponse directe générée par le LLM.
2. **Question sur le statut d'une réservation** → appel function-calling vers PostgreSQL (recherche de la réservation en cours du compte connecté), puis réponse du LLM intégrant ce statut.
3. **Question hors périmètre** :
   - si une agence est identifiable (via la réservation en cours) → la réponse propose directement l'email et le téléphone de cette agence (table agence, PostgreSQL) ;
   - sinon → la réponse simule un transfert vers le formulaire de contact support (US-28), sans perte du contexte de la conversation.

**Hors périmètre de cette PoC** (à traiter plus tard, pas ici) :
- Accessibilité clavier/lecteur d'écran (US-27) : le front Angular de la PoC est un client de démonstration minimal, pas la SPA cible conforme WCAG 2.1 AA.
- Vrais microservices Réservation et Catalogue & Tarification, architecture multi-région : la PoC utilise une seule base PostgreSQL locale, partagée, sans découpage par service ni par région.
- Recherche sémantique (RAG / `VectorStore`), garde-fous avancés de modération.
- Authentification via un vrai fournisseur d'identité (Keycloak) : la PoC a finalement implémenté une authentification JWT maison, simplifiée (email seul, sans mot de passe — voir §8 mis à jour), mais pas la délégation à Keycloak prévue en cible.

> **Au-delà du plan initial** : la PoC a aussi ajouté, en cours de réalisation, un mécanisme de confirmation explicite de l'utilisateur (« cette réponse répond-elle à votre question ? ») avant toute escalade, et une vraie mise en relation en direct avec un conseiller d'agence (WebSocket/STOMP), plutôt qu'une simple simulation de transfert. Voir §7, §8 et §9 mis à jour, et `PoC-Chatbot-Diagrammes.md` pour le détail.

## 2. Pré-requis

- **LLM local** : suivre `PoC-Chatbot-Setup.md` (Ollama, modèle `llama3.2:3b`, dépendance `spring-ai-starter-model-ollama`). Ollama est conteneurisé au même titre que les autres services (cf. §10/§12) : un service `ollama` dans `docker-compose.yaml`, et un service `ollama-pull` qui télécharge automatiquement le modèle au premier démarrage.
- **Docker Desktop** : seul pré-requis pour lancer la base PostgreSQL, le backend et le front — plus besoin d'installer PostgreSQL ni Node.js en local une fois les Dockerfile/`docker-compose.yaml` en place (cf. §12).
- **Frontend (scaffold initial uniquement)** : Node.js LTS + Angular CLI (`npm install -g @angular/cli`), nécessaire une seule fois pour générer le projet (`ng new`, §9) avant de le conteneuriser.

## 3. Squelette applicatif backend

Projet Spring Boot unique simulant le service **Support & Chatbot** :

Dépendances `pom.xml` (en plus de `spring-ai-starter-model-ollama`) :
- `spring-boot-starter-webmvc`
- `spring-boot-starter-data-jpa`
- `spring-boot-starter-validation`
- `postgresql` (driver JDBC)
- `spring-ai-starter-model-session-jdbc` (mémoire de conversation)
- `spring-boot-starter-security` + `io.jsonwebtoken:jjwt-*` (authentification JWT, ajoutées en cours de réalisation — §8)
- `spring-boot-starter-websocket` (relais en direct STOMP, ajoutée en cours de réalisation — §9)

`application.yaml` (en complément de la config Ollama déjà documentée) — valeurs lues depuis des variables d'environnement pour fonctionner aussi bien en local qu'en conteneur (cf. §10) :
```yaml
spring:
  datasource:
    url: jdbc:postgresql://${DB_HOST}:5432/${DB_NAME}
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
  jpa:
    hibernate:
      ddl-auto: validate
  sql:
    init:
      mode: always
  ai:
    ollama:
      base-url: http://${OLLAMA_HOST}:11434
      chat:
        model: ${OLLAMA_MODEL}
    session:
      repository:
        jdbc:
          initialize-schema: always

jwt:
  secret: ${JWT_SECRET}
  expiration: ${JWT_EXPIRATION:3600000}
```

Structure de package effective (« package by feature », pas par couche technique) :
```
com.ycyw.chatbot.chatbot
├── support/                         // chatbot IA + relais en direct
│   ├── ChatbotController            // POST /chatbot/messages, POST /chatbot/escalations
│   ├── ChatbotOrchestrationService  // logique de décision (§7)
│   ├── ChatbotAiConfig              // bean ChatClient, chargement du prompt système
│   ├── tools/
│   │   └── ReservationStatusTool    // @Tool function-calling (§6), lit en base
│   └── realtime/                    // relais en direct WebSocket/STOMP (§9)
│       ├── HandoffRegistry, AgencyPresenceRegistry
│       ├── HandoffController, HandoffMessagingController
│       └── ChatWebSocketConfig, JwtStompChannelInterceptor
├── identity/                         // comptes, agences, authentification JWT (§8)
│   ├── Account / AccountRepository, AuthController
│   ├── AgencyAuthController
│   └── security/ (JwtService, JwtAuthenticationFilter, SecurityConfig)
├── catalog/                          // agences et leurs coordonnées
│   └── Agency, AgencyContact, AgencyContactRepository
└── reservation/
    └── Reservation, ReservationRepository
```

## 4. Modèle de données PoC (PostgreSQL)

Schéma minimal (`schema.sql`), repris **à l'identique des noms de tables/entités** du modèle de données cible (§9 de la proposition d'architecture : `ACCOUNT`, `AGENCY`, `AGENCY_CONTACT`, `RESERVATION`), avec seulement un sous-ensemble des colonnes pertinentes pour la démo :

```sql
CREATE TABLE account (
    id      UUID PRIMARY KEY,
    name    TEXT NOT NULL,
    email   TEXT NOT NULL
);

CREATE TABLE agency (
    id      UUID PRIMARY KEY,
    name    TEXT NOT NULL
);

CREATE TABLE agency_contact (
    agency_id   UUID PRIMARY KEY REFERENCES agency(id),
    email       TEXT NOT NULL,
    phone       TEXT NOT NULL
);

CREATE TABLE reservation (
    id          TEXT PRIMARY KEY,
    status      TEXT NOT NULL,
    start_date  TIMESTAMP NOT NULL,
    end_date    TIMESTAMP NOT NULL,
    account_id  UUID REFERENCES account(id),
    agency_id   UUID REFERENCES agency(id)
);

-- Ajoutée en cours de réalisation (§9) : historique des messages échangés une fois une
-- conversation basculée en relais direct avec une agence (escalation "agency_live").
CREATE TABLE handoff_message (
    id              UUID PRIMARY KEY,
    conversation_id TEXT NOT NULL,
    author          TEXT NOT NULL,
    text            TEXT NOT NULL,
    sent_at         TIMESTAMP NOT NULL
);
```

`agency_contact` reprend exactement la relation `AGENCY ||--o| AGENCY_CONTACT : has` du modèle cible (clé = `agency_id`, comme `NOTIFICATION_PREFERENCE`/`ACCOUNT`) : le contact n'est pas dupliqué dans `agency`, il faut joindre les deux tables pour l'obtenir, comme en cible.

Données de démo (`data.sql`), chargées automatiquement au démarrage (`spring.sql.init.mode: always`), volontairement sur **plusieurs comptes, réservations et agences distinctes** pour pouvoir tester l'isolation des données (§6, §11) :

| Compte | Réservation | Statut | Dates | Agence (contact) |
|---|---|---|---|---|
| Compte A — `demo@ycyw.example` (« Jeanne Dupont »), compte « incarné » par le front (§9) | `RES-123` | `ongoing` | 24/12/2026 09:00 → 31/12/2026 17:00 | Agence Paris (email/téléphone A) |
| Compte B — `autre.client@ycyw.example` (« Marc Durand ») | `RES-456` | `confirmed` | 02/02/2027 12:10 → 30/03/2027 21:30 | Agence Lyon (email/téléphone B, différents de l'agence A) |
| Compte C — `sans.reservation@ycyw.example` | *(aucune)* | — | — | — |

Le compte C (sans réservation en cours) sert à forcer la branche « aucune agence identifiable » (escalade vers le support, §7) ; le compte B n'est **jamais** celui incarné par le front — il n'existe que pour vérifier, côté sécurité, qu'il n'est jamais exposé à la place du compte A (§6, §11).

## 5. Intégration `ChatClient`

- Mémoire de conversation : `ChatMemory` fourni par Spring AI, une session = un `conversationId` transmis par le front (généré côté Angular, cf. §9).
- Template de prompt FAQ : base minimale à couvrir pour la démo —
  - conditions d'annulation (ex. "annulation possible jusqu'à 48h avant le départ, au-delà 25 % de frais"),
  - documents obligatoires (pièce d'identité + permis de conduire en cours de validité, socle minimal US-24).

## 6. Function calling — statut de réservation

Outil `@Tool` (`ReservationStatusTool`) : prend l'`accountId` du compte connecté (résolu côté serveur à partir de la requête, cf. §8, pas saisi par le client), interroge `ReservationRepository` (PostgreSQL) pour trouver **sa** réservation en cours (`WHERE account_id = :accountId`), et retourne le statut ainsi que l'`agency_id` associé. Déclaré pour que le modèle l'invoque lui-même quand il détecte une question de statut (pas de branche conditionnelle codée en dur côté prompt), conformément au choix fait en §10 de la proposition d'architecture.

**Point de sécurité (isolation entre clients)** : la signature de l'outil ne prend **jamais** de `reservationId` librement extrait du texte de la question par le LLM — uniquement l'`accountId` de la session en cours. Même si un client tape explicitement « donne-moi le statut de RES-456 » (réservation d'un autre compte, cf. §4), le modèle ne peut invoquer l'outil qu'avec son propre `accountId` ; la requête SQL ne retourne donc jamais que la réservation du compte réellement connecté, jamais celle d'un autre, quel que soit le texte saisi. C'est le scénario de test #5 du §11.

## 7. Logique d'escalade

> **Mise à jour** : le plan initial faisait reposer la décision d'escalade uniquement sur le jugement du LLM (réponse « fiable » ou non). En pratique, cette décision n'était pas fiable à 100 % avec `llama3.2:3b` (cf. `PoC-Chatbot-Fonctionnement.md`, §2). Le comportement finalement implémenté ajoute une étape de confirmation explicite de l'utilisateur :

Dans `ChatbotOrchestrationService` :
1. `handle(...)` génère la réponse du LLM. Si elle est le sentinel `NON_RESOLU`, elle est remplacée par un message de repli générique — **sans escalader automatiquement**. Dans tous les cas (réponse FAQ, statut de réservation, ou repli), le front affiche ensuite « Cette réponse répond-elle à votre question ? ».
2. Si l'utilisateur répond « Non », le front appelle `escalate(...)`, qui relit l'`agency_id` éventuellement résolu plus tôt dans la conversation (via l'outil de statut de réservation) :
   - agence résolue **et en ligne** → ouverture d'un relais en direct avec un conseiller (`escalation: "agency_live"`, §9) ;
   - agence résolue mais hors ligne → contact (email, téléphone) de cette agence (`escalation: "agency_contact"`) ;
   - aucune agence résolue → message simulant une demande de contact support, US-28 (`escalation: "support_transfer"`).

## 8. Endpoints REST

`POST /auth/login` (`{ email }`) et `POST /auth/agency-login` (`{ email }`) — authentification simplifiée (pas de mot de passe), renvoient un JWT à transmettre en `Authorization: Bearer <token>` sur tous les appels suivants (ajouté en cours de réalisation, remplace l'`accountId` fixe envisagé initialement).

`POST /chatbot/messages`, avec CORS ouvert pour `http://localhost:4200` (origine du front Angular) :
```json
{
  "conversationId": "demo-1",
  "accountId": "11111111-1111-1111-1111-111111111111",
  "message": "Quel est le statut de ma réservation en cours ?"
}
```
Sortie (`escalation` toujours `null` à ce stade, cf. §7) :
```json
{
  "reply": "Votre réservation est en cours (du 24 décembre 2026 à 9h00 au 31 décembre 2026 à 17h00).",
  "escalation": null
}
```

`POST /chatbot/escalations` (ajouté en cours de réalisation), appelé quand l'utilisateur répond « Non » à la confirmation :
```json
{
  "conversationId": "demo-1",
  "accountId": "11111111-1111-1111-1111-111111111111"
}
```
Sortie (exemple, agence identifiée mais hors ligne) :
```json
{
  "reply": "Je ne peux pas répondre à cette question. Vous pouvez contacter directement votre agence : contact@agence-paris.ycyw.example / +33 1 23 45 67 89.",
  "escalation": "agency_contact"
}
```

## 9. Front Angular

> **Mise à jour** : le plan initial envisageait un unique composant de chat minimal, sans routing ni authentification, avec un `accountId` fixe codé en dur. Le front réalisé va au-delà :

- Écran de sélection de profil (`/`) : « Je suis un client » ou « Je suis une agence », chacun avec son propre écran de connexion par email (`POST /auth/login` / `POST /auth/agency-login`) et son JWT stocké côté client (`localStorage`).
- Composant `Chat`, partagé entre les deux rôles (`viewerRole: 'user' | 'agency'`) :
  - côté client : `conversationId` généré une fois (`crypto.randomUUID()`) et conservé en `localStorage` ; appelle `POST /chatbot/messages`, affiche la réponse puis la confirmation Oui/Non (§7), et bascule en relais direct (STOMP) si l'escalade renvoie `"agency_live"`.
  - côté agence : pas de confirmation ni d'appel au LLM, l'agent répond toujours en direct sur la conversation sélectionnée.
- `AgencyDashboard` : liste des conversations en attente pour l'agence connectée, rafraîchie par polling REST toutes les 5 secondes (`GET /handoff/conversations`), sélection d'une conversation pour y répondre.
- `RealtimeChatService` : fine enveloppe autour de `@stomp/stompjs` pour le relais en direct (connexion `/ws`, abonnement à `/topic/handoff/{conversationId}`).

Le détail de ce mécanisme de relais (classes, séquence complète) est schématisé dans `PoC-Chatbot-Diagrammes.md`.

## 10. Conteneurisation (Docker)

Quatre services tournent en conteneur (`docker-compose.yaml` à la racine du dépôt) : base PostgreSQL, Ollama (+ un service `ollama-pull` qui télécharge le modèle), backend et front.

```yaml
services:
    db:
        image: postgres:16
        environment:
            POSTGRES_USER: ${POSTGRES_USER}
            POSTGRES_PASSWORD: ${POSTGRES_PASSWORD}
            POSTGRES_DB: ${POSTGRES_DB}
        ports:
            - "5432:5432"
        volumes:
            - ./back/src/main/resources/schema.sql:/docker-entrypoint-initdb.d/1-schema.sql
            - ./back/src/main/resources/data.sql:/docker-entrypoint-initdb.d/2-data.sql

    ollama:
        image: ollama/ollama
        ports:
            - "11434:11434"
        volumes:
            - ollama_data:/root/.ollama

    ollama-pull:
        image: ollama/ollama
        depends_on:
            - ollama
        environment:
            OLLAMA_HOST: ollama:11434
            OLLAMA_MODEL: ${OLLAMA_MODEL}
        entrypoint: ["/bin/sh", "-c", "sleep 2 && ollama pull $$OLLAMA_MODEL"]

    backend:
        build: ./back
        environment:
            DB_HOST: db
            DB_NAME: ${POSTGRES_DB}
            DB_USERNAME: ${POSTGRES_USER}
            DB_PASSWORD: ${POSTGRES_PASSWORD}
            OLLAMA_HOST: ollama
            OLLAMA_MODEL: ${OLLAMA_MODEL}
            JWT_SECRET: ${JWT_SECRET}
            JWT_EXPIRATION: ${JWT_EXPIRATION}
        ports:
            - "8080:8080"
        depends_on:
            - db
            - ollama-pull

    front:
        build: ./front
        ports:
            - "4200:80"
        depends_on:
            - backend

volumes:
    ollama_data:
```

Configuration via un fichier `.env` à la racine (copié depuis `.env.example`) : identifiants PostgreSQL, modèle Ollama, secret et expiration JWT.

Démarrage de toute la PoC : `docker compose up --build`, puis ouvrir `http://localhost:4200`. Voir `README.md` (racine) pour le détail complet (pré-requis, jeux de données, scénarios de test).

**Point d'attention CORS** : le front (`http://localhost:4200`) et le backend (`http://localhost:8080`) restent deux origines distinctes même conteneurisés ; `SecurityConfig` autorise explicitement cette origine (REST et WebSocket).

## 11. Scénarios de démonstration

Déplacés et étendus dans `README.md` (racine du dépôt), §8 « Scénarios de test » — ils couvrent désormais, en plus des 3 cas d'usage initiaux (FAQ, statut de réservation, hors périmètre), le mécanisme de confirmation Oui/Non et les trois issues d'un « Non » (mise en relation en direct, coordonnées agence, transfert support), ainsi que le test de sécurité d'isolation entre comptes.

## 12. Limites assumées et suite

- Schéma PostgreSQL de cette PoC est volontairement simplifié : une seule base locale, pas de découpage par service ni par région.
- Authentification JWT maison, simplifiée (email seul, pas de mot de passe, pas de délégation à un fournisseur d'identité externe) : `accountId`/`agencyId` sont dérivés du token signé côté serveur, pas d'un champ de requête — contrairement au plan initial, l'isolation entre comptes ne dépend donc plus uniquement du texte de la conversation (cf. test de sécurité, §11), mais le jeton lui-même reste émis sans vérification de mot de passe (email seul suffit à s'authentifier comme n'importe quel compte de démo).
- `HandoffRegistry` et `AgencyPresenceRegistry` (sessions de relais en direct, présence des agences) sont en mémoire : perdues au redémarrage du backend, pas de coordination multi-instance (détail dans `PoC-Chatbot-Diagrammes.md`).
- Pas de notification push vers l'agence à l'ouverture d'un relais (polling REST toutes les 5 secondes, §9).
- Le `docker-compose.yaml` est un confort de démo mono-hôte : il ne préfigure pas le déploiement cible (Azure Container Apps, §11 de la proposition d'architecture), juste un moyen de lancer la PoC d'une seule commande.
- À remplacer, pour la cible : vrais appels aux services Réservation et Catalogue & Tarification (`GET /reservations/{id}`, `GET /agencies/{id}`) plutôt qu'un accès direct à une base partagée, un vrai fournisseur d'identité (Keycloak) à la place du JWT maison, et intégration dans la vraie SPA Angular (US-27, accessibilité, compris).
- Choix définitif du moteur IA (OpenAI vs Ollama auto-hébergé) et usage d'un `VectorStore` pour la FAQ : restent des points de cadrage ouverts (§15 de la proposition d'architecture), non tranchés par cette PoC qui utilise Ollama par défaut.
- Pas de garde-fous de modération avancés dans cette version : à ajouter avant toute mise en production.
