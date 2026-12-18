# Diagrammes — chatbot, confirmation et mise en relation agence

Ce document complète `PoC-Chatbot-Fonctionnement.md` (qui décrit uniquement le trajet `POST /chatbot/messages`, avant l'introduction de l'authentification et du relais agence) avec une vue d'ensemble à jour du système tel qu'implémenté dans `back/` et `front/` : le cycle réponse → question "cette réponse vous convient-elle ?" → escalade (mise en relation live, coordonnées agence, ou transfert support), et la **prise de relais de la conversation par l'agence** (un humain qui répond à la place du bot) lorsque cette escalade aboutit à une mise en relation live.

## 1. Diagramme de classes

Vue centrée sur les classes qui portent la logique métier (orchestration, escalade, relais temps réel) et leurs dépendances directes. Les détails techniques (Lombok, JPA, validation) sont omis quand ils n'aident pas à comprendre le flux.

```mermaid
classDiagram
    direction LR

    class ChatbotController {
        +postMessage(ChatRequest) ChatResponse
        +postEscalation(EscalationRequest) ChatResponse
    }

    class ChatRequest {
        <<record>>
        +String conversationId
        +UUID accountId
        +String message
    }

    class EscalationRequest {
        <<record>>
        +String conversationId
        +UUID accountId
    }

    class ChatResponse {
        <<record>>
        +String reply
        +String escalation
    }

    class ChatbotOrchestrationService {
        -Map~String,UUID~ resolvedAgencyByConversation
        +handle(conversationId, accountId, message) ChatResponse
        +escalate(conversationId, accountId) ChatResponse
        -isUnresolved(reply) boolean
        -supportFallback() ChatResponse
    }

    class ReservationStatusTool {
        -UUID accountId
        -UUID resolvedAgencyId
        -boolean reservationFound
        +getCurrentReservationDetails() String
    }

    class AgencyPresenceRegistry {
        +markOnline(agencyId, sessionId)
        +markOffline(sessionId)
        +isOnline(agencyId) boolean
    }

    class HandoffRegistry {
        +open(conversationId, accountId, agencyId)
        +find(conversationId) Optional~HandoffSession~
        +findForAgency(agencyId) List~HandoffSession~
        +close(conversationId)
    }

    class HandoffSession {
        <<record>>
        +String conversationId
        +UUID accountId
        +UUID agencyId
    }

    class HandoffController {
        +conversations(agencyId) List~HandoffConversationSummary~
        +messages(conversationId, principalId) List~HandoffMessageView~
    }

    class HandoffMessagingController {
        +send(conversationId, HandoffMessage, accessor) void
    }

    class HandoffChatMessage {
        +UUID id
        +String conversationId
        +String author
        +String text
        +Instant sentAt
    }

    class JwtStompChannelInterceptor {
        +preSend(message, channel) Message
    }

    class AgencyPresenceEventListener {
        +onDisconnect(SessionDisconnectEvent) void
    }

    class JwtService {
        +generateToken(id, PrincipalType) String
        +extractAccountId(token) UUID
        +extractPrincipalType(token) PrincipalType
    }

    class PrincipalType {
        <<enumeration>>
        CLIENT
        AGENCY
    }

    class AgencyContactRepository
    class Agency {
        +UUID id
        +String name
    }
    class AgencyContact {
        +UUID agencyId
        +String email
        +String phone
    }
    class Reservation {
        +String id
        +String status
        +LocalDateTime startDate
        +LocalDateTime endDate
    }

    ChatbotController --> ChatRequest
    ChatbotController --> EscalationRequest
    ChatbotController --> ChatResponse
    ChatbotController --> ChatbotOrchestrationService

    ChatbotOrchestrationService --> ReservationStatusTool : crée (1 par message)
    ChatbotOrchestrationService --> AgencyPresenceRegistry : isOnline(agencyId)
    ChatbotOrchestrationService --> HandoffRegistry : open(...)
    ChatbotOrchestrationService --> AgencyContactRepository : findById(agencyId)
    ChatbotOrchestrationService --> ChatResponse : construit

    ReservationStatusTool --> AgencyContactRepository
    ReservationStatusTool ..> Reservation : lit
    ReservationStatusTool ..> Agency : résout resolvedAgencyId

    AgencyContactRepository --> AgencyContact
    AgencyContact --> Agency : @OneToOne (agency_id)
    Reservation --> Agency
    Reservation --> ChatbotOrchestrationService : agencyId mis en cache\n(resolvedAgencyByConversation)

    HandoffRegistry --> HandoffSession : stocke (en mémoire)
    HandoffController --> HandoffRegistry
    HandoffController --> HandoffChatMessage : historique persisté
    HandoffMessagingController --> HandoffRegistry : vérifie la session
    HandoffMessagingController --> HandoffChatMessage : persiste

    JwtStompChannelInterceptor --> JwtService : décode le JWT (CONNECT)
    JwtStompChannelInterceptor --> AgencyPresenceRegistry : markOnline (si AGENCY)
    AgencyPresenceEventListener --> AgencyPresenceRegistry : markOffline (déconnexion)
    JwtService --> PrincipalType
```

**Points clés à retenir de ce diagramme :**
- `ChatbotOrchestrationService.resolvedAgencyByConversation` est le seul lien entre la phase "chat IA" (sans état d'agence côté client) et la phase d'escalade : c'est l'agence résolue par `ReservationStatusTool` lors d'un échange *précédent* de la même conversation qui est réutilisée au moment de `escalate(...)`.
- `HandoffRegistry` et `AgencyPresenceRegistry` sont **en mémoire, non persistés** (cf. commentaires dans le code) : perdus au redémarrage du backend, pas de coordination multi-instance. Seul `HandoffChatMessage` (table `handoff_message`) est réellement en base, pour permettre de rejouer l'historique du relais direct après un rafraîchissement de page.

## 2. Diagramme de séquence — réponse du bot, confirmation et escalade

Décrit le trajet complet d'un message : réponse du LLM, question "cette réponse vous convient-elle ?", puis les 3 issues possibles d'une réponse "non".

```mermaid
sequenceDiagram
    actor U as Client (navigateur)
    participant F as Chat (Angular)
    participant C as ChatbotController
    participant O as ChatbotOrchestrationService
    participant AI as ChatClient (Spring AI)<br/>+ ReservationStatusTool
    participant APR as AgencyPresenceRegistry
    participant HR as HandoffRegistry
    participant ACR as AgencyContactRepository

    U->>F: saisit un message
    F->>C: POST /chatbot/messages<br/>{conversationId, accountId, message}
    C->>O: handle(conversationId, accountId, message)
    O->>AI: prompt().tools(reservationTool).call()
    opt le LLM invoque l'outil
        AI->>AI: ReservationStatusTool.getCurrentReservationDetails()
        AI-->>O: resolvedAgencyId (mémorisé dans<br/>resolvedAgencyByConversation)
    end
    AI-->>O: texte de réponse (ou sentinel NON_RESOLU)
    alt réponse jugée NON_RESOLU
        O-->>C: ChatResponse("Je n'ai pas d'information précise…", null)
    else réponse normale
        O-->>C: ChatResponse(reply, null)
    end
    C-->>F: 200 { reply, escalation: null }
    F-->>U: affiche la réponse + "Cette réponse répond-elle à votre question ?" (Oui / Non)

    alt U clique "Oui"
        F-->>F: masque les boutons, rien d'autre ne se passe
    else U clique "Non"
        F->>C: POST /chatbot/escalations<br/>{conversationId, accountId}
        C->>O: escalate(conversationId, accountId)
        O->>O: agencyId = resolvedAgencyByConversation.get(conversationId)
        alt agencyId connu ET agence en ligne
            O->>APR: isOnline(agencyId) → true
            O->>HR: open(conversationId, accountId, agencyId)
            O-->>C: ChatResponse("Je vous mets en relation…", "agency_live")
            C-->>F: 200 { escalation: "agency_live" }
            F->>F: connectRealtime() → bascule en liveMode :<br/>l'agence prend le relais, le bot ne répondra plus<br/>sur cette conversation (cf. §3)
        else agencyId connu, agence hors ligne
            O->>ACR: findById(agencyId)
            ACR-->>O: email, téléphone
            O-->>C: ChatResponse("…coordonnées de l'agence…", "agency_contact")
            C-->>F: 200 { escalation: "agency_contact" }
            F-->>U: affiche email / téléphone de l'agence
        else aucune agence résolue
            O-->>C: ChatResponse("Je transmets votre demande au support…", "support_transfer")
            C-->>F: 200 { escalation: "support_transfer" }
            F-->>U: affiche le message de transfert support
        end
    end
```

## 3. Diagramme de séquence — l'agence prend le relais de la conversation (WebSocket/STOMP)

Suite logique du cas `agency_live` ci-dessus : une fois `HandoffRegistry.open(...)` appelé côté serveur, le dialogue bascule sur une connexion STOMP, partagée par le client et l'agence via un même topic. **À partir de cet instant, c'est l'agence — un humain, pas le bot — qui prend la main sur la conversation : le LLM (`ChatbotOrchestrationService`) n'est plus jamais sollicité sur cette `conversationId`, que ce soit côté client ou côté agence.** Côté client, le composant `Chat` bascule son signal `liveMode` à `true` dès réception de `escalation: "agency_live"` ; tant que `liveMode` est vrai, `onSubmit()` envoie systématiquement via `RealtimeChatService.sendMessage(...)` (STOMP) et plus jamais via `ChatService.sendMessage(...)` (`/chatbot/messages`). Côté agence, c'est la même condition (`viewerRole === 'agency'`) qui s'applique dès l'ouverture de la conversation : l'agent répond toujours en direct, jamais via le bot.

```mermaid
sequenceDiagram
    actor Ag as Agent agence
    participant D as AgencyDashboard (Angular)
    participant WS as ChatWebSocketConfig<br/>(/ws, broker /topic)
    participant JI as JwtStompChannelInterceptor
    participant APR as AgencyPresenceRegistry
    participant HC as HandoffController
    participant HR as HandoffRegistry
    participant HM as HandoffMessagingController
    participant DB as handoff_message (PostgreSQL)
    actor U as Client

    Note over Ag,D: Préalable : l'agence se connecte au tableau de bord
    Ag->>D: ouvre /agence/dashboard
    D->>WS: CONNECT (header Authorization: Bearer <JWT agence>)
    WS->>JI: preSend(CONNECT)
    JI->>JI: décode le JWT → id=agencyId, type=AGENCY
    JI->>APR: markOnline(agencyId, sessionId)
    Note right of APR: c'est cette connexion active qui rend<br/>isOnline(agencyId) vrai côté orchestration (§2)

    loop toutes les 5s (polling, pas de push)
        D->>HC: GET /handoff/conversations (JWT agence)
        HC->>HR: findForAgency(agencyId)
        HR-->>HC: [HandoffSession(conversationId, accountId, agencyId), ...]
        HC-->>D: [{conversationId, accountName}, ...]
    end
    Ag->>D: sélectionne la conversation apparue dans la liste
    Note over Ag,D: L'agence prend ainsi le relais de la conversation :<br/>aucune autre action serveur n'est nécessaire, la simple<br/>sélection donne accès au topic STOMP de cette conversation.
    D->>HC: GET /handoff/conversations/{id}/messages (JWT agence)
    HC-->>D: historique persisté (vide au premier accès)
    D->>WS: SUBSCRIBE /topic/handoff/{conversationId}

    U->>WS: SUBSCRIBE /topic/handoff/{conversationId}<br/>(déjà connecté depuis l'escalade "agency_live")

    Ag->>D: tape une réponse
    D->>WS: SEND /app/handoff/{conversationId}/send {text}
    WS->>HM: send(conversationId, message, sessionAttributes)
    HM->>HR: find(conversationId)
    HR-->>HM: session (vérifie principalId == session.agencyId())
    HM->>DB: save(HandoffChatMessage(author="agency", text, sentAt))
    HM->>WS: convertAndSend(/topic/handoff/{conversationId}, {author:"agency", text})
    WS-->>D: diffusion (y compris à l'agence elle-même)
    WS-->>U: diffusion → affiché dans le chat du client

    Note over U,Ag: Le client peut répondre de la même façon<br/>(SEND avec son propre JWT, author="user")

    opt l'agence ferme l'onglet / se déconnecte
        WS->>JI: DISCONNECT
        Note over JI: géré par AgencyPresenceEventListener
        JI-->>APR: markOffline(sessionId)
    end
```

## 4. Limites assumées (rappel)

- **Pas de notification push** vers l'agence à l'ouverture d'un relais : le tableau de bord découvre la nouvelle conversation au prochain polling (5 s), pas instantanément.
- **`HandoffRegistry` et `AgencyPresenceRegistry` sont en mémoire** : un redémarrage du backend perd toutes les sessions de relais actives et le statut "en ligne" des agences (le client garde son historique grâce à `handoff_message`, mais le lien avec l'agence doit être rouvert).
- **Un seul jeton par rôle côté front** (`authToken` / `agencyToken` dans `localStorage`) : tester le parcours client et le parcours agence dans le même navigateur nécessite que l'intercepteur HTTP choisisse le bon jeton selon la route (`/agence/**` vs le reste), cf. `auth.interceptor.ts`.
- **`resolvedAgencyByConversation` ne survit pas à un redémarrage** (simple `ConcurrentHashMap`) : si l'agence n'a jamais été résolue dans la conversation (aucune consultation de réservation), un "Non" tombe systématiquement sur `support_transfer`, jamais sur `agency_contact`/`agency_live`.
- **La prise de relais est définitive pour la conversation** : une fois `agency_live` déclenché, rien ne permet de "rendre la main" au bot IA (pas d'appel à `HandoffRegistry.close(...)` implémenté côté code) — le client reste en `liveMode` jusqu'à la fin de la session, même si l'agence se déconnecte entre-temps (elle redevient alors simplement injoignable, sans retour automatique au bot).
