# Fonctionnement du chatbot (PoC US-30)

Ce document décrit le trajet réel d'un échange avec le chatbot, de l'appel HTTP authentifié jusqu'à la réponse, la question de confirmation, et l'escalade éventuelle. Il complète `PoC-Chatbot-Plan.md` (conception initiale) et `PoC-Chatbot-Setup.md` (installation) en documentant l'implémentation telle qu'elle existe aujourd'hui dans `back/` et `front/`. Pour les diagrammes de classes et de séquence détaillés (dont la prise de relais WebSocket/STOMP), voir `PoC-Chatbot-Diagrammes.md`.

Toutes les requêtes HTTP ci-dessous sont authentifiées par un JWT (`Authorization: Bearer <token>`, obtenu via `POST /auth/login`), transmis automatiquement par le front Angular (cf. §4).

## 1. Séquence d'une requête

```mermaid
sequenceDiagram
    participant C as Front Angular<br/>(Chat, viewerRole=client)
    participant F as JwtAuthenticationFilter<br/>(Spring Security)
    participant O as Orchestration<br/>(ChatbotController → ChatbotOrchestrationService)
    participant A as ChatClient (Spring AI)<br/>SessionMemoryAdvisor + ToolCallingAdvisor
    participant M as Ollama<br/>llama3.2:3b
    participant P as PostgreSQL

    C->>F: POST /chatbot/messages<br/>Authorization: Bearer <JWT>
    F->>F: décode le JWT → accountId, PrincipalType.CLIENT
    F->>O: handle(conversationId, accountId, message)
    O->>A: .prompt().tools(reservationTool)
    A->>P: lit l'historique (ai_session_event)
    A->>M: prompt + historique + schéma d'outil

    rect rgba(185, 119, 14, 0.08)
    note over A,P: boucle d'appel d'outil — seulement si le modèle la juge nécessaire
    M->>A: appelle getCurrentReservationDetails()
    A->>P: ... WHERE account_id = :accountId (fixé serveur)
    P->>A: statut, dates, agence (nom/email/téléphone)
    A->>M: résultat injecté dans le contexte
    end

    M->>A: réponse texte finale (ou sentinel NON_RESOLU)
    A->>P: persiste le tour (ai_session_event)
    A->>O: texte de réponse
    O->>C: { reply, escalation: null }
    C-->>C: affiche la réponse + "Cette réponse répond-elle à votre question ?" (Oui/Non)
```

**Point de sécurité** : le filtre `WHERE account_id = :accountId` garantit qu'un client ne voit jamais la réservation d'un autre compte. Cet `accountId` est fixé **par le serveur** — extrait du JWT authentifié par `JwtAuthenticationFilter`, jamais lu dans un champ de requête ni extrait du texte envoyé par le modèle — même si le client écrit explicitement « donne-moi le statut de RES-456 ». C'est une garantie structurelle, indépendante de ce que le LLM décide de faire.

## 2. Le cas « hors périmètre » (sentinel `NON_RESOLU`)

Si la réponse du modèle est le sentinel `NON_RESOLU` (ou une hallucination d'appel d'outil en texte brut, détectée par un pattern de repli), `ChatbotOrchestrationService.handle()` ne tente **plus** d'escalader automatiquement : il retourne un message générique neutre (« Je n'ai pas d'information précise à ce sujet. »), avec `escalation: null`. Que la réponse soit « confiante » (FAQ, statut de réservation) ou qu'elle soit ce message de repli, le front affiche systématiquement la question de confirmation (§3) — c'est elle qui décide s'il faut escalader, pas le LLM seul.

> Ce choix corrige une limite observée avec `llama3.2:3b` (3 milliards de paramètres) : le modèle suit parfois mal la consigne `NON_RESOLU`, ou invoque l'outil de statut sans qu'on le lui demande — une décision d'escalade prise uniquement sur son texte n'était donc pas fiable à 100 %. Seul le filtre SQL par `accountId` (§1) reste une garantie structurelle, indépendante de tout texte généré par le modèle ; la fiabilité de l'escalade, elle, repose maintenant sur une confirmation explicite de l'utilisateur plutôt que sur le jugement du LLM.

## 3. Confirmation et décision d'escalade

À la réception de toute réponse (`POST /chatbot/messages`), le front affiche « Cette réponse répond-elle à votre question ? » (Oui / Non) :

- **Oui** → les boutons disparaissent, aucun appel réseau supplémentaire.
- **Non** → le front appelle `POST /chatbot/escalations` (`{ conversationId, accountId }`), qui déclenche `ChatbotOrchestrationService.escalate(...)`. Cette méthode relit l'agence éventuellement déjà résolue dans la conversation (`resolvedAgencyByConversation`, alimentée par `ReservationStatusTool` lors d'un échange précédent) :

| `escalation` | Condition | Résultat |
|---|---|---|
| `"agency_live"` | Une agence a été résolue **et** elle est en ligne (`AgencyPresenceRegistry.isOnline`) | `HandoffRegistry.open(...)` ouvre une session de relais ; le front bascule en mode temps réel (WebSocket/STOMP, voir §5) |
| `"agency_contact"` | Une agence a été résolue, mais elle est hors ligne | Email + téléphone de l'agence (table `agency_contact`) |
| `"support_transfer"` | Aucune agence identifiable dans la conversation | Message de prise en charge simulée (US-28), sans perte du contexte déjà échangé |

## 4. Authentification

- `POST /auth/login` (`{ email }`, sans mot de passe) et `POST /auth/agency-login` renvoient un JWT signé (`JwtService`), portant l'identifiant (compte ou agence) et un claim `type` (`CLIENT`/`AGENCY`).
- `JwtAuthenticationFilter` décode ce token sur chaque requête REST et peuple le contexte de sécurité Spring (`UsernamePasswordAuthenticationToken`), avec le rôle `ROLE_USER` ou `ROLE_AGENCY` (`SecurityConfig`).
- Le même JWT est réutilisé pour authentifier la connexion WebSocket/STOMP (`JwtStompChannelInterceptor`, voir §5 et `PoC-Chatbot-Diagrammes.md`).

## 5. Mise en relation en direct (aperçu)

Quand `escalate(...)` renvoie `"agency_live"`, la conversation bascule sur un canal temps réel (STOMP sur `/ws`, topic `/topic/handoff/{conversationId}`) : le client et un conseiller d'agence (connecté sur son tableau de bord) échangent directement, sans plus jamais solliciter le LLM sur cette conversation. L'historique de ce relais est persisté (table `handoff_message`) pour pouvoir être rejoué après un rafraîchissement de page. Le détail complet (découverte de la conversation côté agence par polling, authentification STOMP, diffusion des messages) est schématisé dans `PoC-Chatbot-Diagrammes.md` (§3).

## 6. Pile technique

- Spring Boot 4.2, Spring Security (JWT maison, pas de fournisseur externe)
- Spring AI 2.1 (`spring-ai-starter-model-session-jdbc` pour la mémoire conversationnelle)
- Ollama — modèle `llama3.2:3b`
- PostgreSQL 16
- `spring-boot-starter-websocket` (STOMP) pour le relais en direct
- Angular 22 (front, `viewerRole` client/agence)

## 7. Fichiers clés

| Fichier | Rôle |
|---|---|
| `ChatbotController` | Expose `POST /chatbot/messages` et `POST /chatbot/escalations`, validation (`@Valid`) |
| `ChatbotOrchestrationService` | Appelle le `ChatClient` (`handle`), applique la logique d'escalade sur confirmation (`escalate`, §3) |
| `EscalationRequest` | Corps de `POST /chatbot/escalations` (`conversationId`, `accountId`) |
| `ReservationStatusTool` | Outil `@Tool` sans paramètre exposé au LLM ; `accountId` figé côté serveur, mémorise l'agence résolue |
| `ChatbotAiConfig` | Bean `ChatClient` ; charge le system prompt depuis `prompts/chatbot-system-prompt.md` |
| `prompts/chatbot-system-prompt.md` | FAQ (annulation, modification, documents), instruction du sentinel `NON_RESOLU`, langue de réponse |
| `JwtService` / `JwtAuthenticationFilter` / `SecurityConfig` | Émission/validation des JWT, règles d'autorisation par endpoint |
| `AgencyPresenceRegistry` / `HandoffRegistry` | Présence des agences et sessions de relais en direct (en mémoire) |
| `HandoffController` / `HandoffMessagingController` | Liste des conversations en attente (REST, polling) et relais des messages (STOMP) |
