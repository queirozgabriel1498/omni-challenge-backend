# Relatório de Bugs — Backend omni-challenge

---

## Bug 1 — Falha do provedor é engolida silenciosamente no envio de resposta

**Sintoma:**
O atendente envia uma mensagem e o frontend sempre recebe `deliveryStatus: "SENT"`, mesmo quando o provedor falha (~30% das vezes). O usuário acha que a mensagem foi entregue, mas na verdade ela nunca saiu do sistema. Não há nenhum feedback de erro.

**Causa raiz:**
Em `InboxService.sendReply()` (linhas 103–109), o `deliveryStatus` é definido como `SENT` **antes** da chamada ao provedor, e o `catch` da exceção está completamente vazio:

```java
message.setDeliveryStatus(DeliveryStatus.SENT);  // seta SENT antes de tentar
messages.save(message);

try {
    providerClient.send(...);
} catch (Exception e) {
    // vazio — exceção engolida
}
```

Dois problemas combinados:
1. O status deveria começar como `PENDING` e ser atualizado para `SENT` ou `FAILED` conforme resultado do provedor.
2. O `catch` vazio ignora a falha — deveria atualizar o status para `FAILED`.

**Como foi corrigido:**
O `deliveryStatus` agora começa como `PENDING` antes do `save` inicial. Após a chamada ao provedor, é atualizado para `SENT` (sucesso) ou `FAILED` (exceção), e um segundo `save` persiste o resultado.

```java
message.setDeliveryStatus(DeliveryStatus.PENDING);
messages.save(message);

try {
    providerClient.send(...);
    message.setDeliveryStatus(DeliveryStatus.SENT);
} catch (Exception e) {
    message.setDeliveryStatus(DeliveryStatus.FAILED);
}
messages.save(message);
```

**Justificativa:**
O fluxo agora reflete o ciclo de vida real: a mensagem é registrada como pendente, tentamos enviar, e o resultado é persistido. O frontend recebe o status verdadeiro e pode exibir o feedback correto. Resolve a causa raiz (status prematuro + exceção ignorada).

---

## Bug 2 — Mensagens ordenadas por ID de inserção em vez de data de envio

**Sintoma:**
Ao abrir a conversa da Maria Souza, as mensagens aparecem fora de ordem cronológica. A mensagem "numero do pedido: 4421" (enviada em `base+2min`) aparece por último na thread, depois de "Podem verificar?" (enviada em `base+10min`). O usuário vê a conversa numa sequência que não faz sentido.

**Causa raiz:**
Em `Repositories.java` (linha 18), a query `findByConversationIdOrderByIdAsc` ordena por `id` (auto-increment) em vez de `sentAt`. Como o ID é gerado na ordem de inserção no banco, e não na ordem cronológica da mensagem, qualquer mensagem que chegue fora de ordem (ex: webhook com `sentAt` anterior) fica posicionada errada.

O seed demonstra isso: a msg4 (`sentAt: base+2min`) foi inserida após a msg3 (`sentAt: base+10min`), então recebeu um ID maior e aparece depois na listagem.

```java
// Errado: ordena pela ordem de inserção no banco
List<Message> findByConversationIdOrderByIdAsc(Long conversationId);
```

**Como foi corrigido:**
Renomeado o método no repositório de `findByConversationIdOrderByIdAsc` para `findByConversationIdOrderBySentAtAsc`, e atualizada a referência em `getMessages()`.

```java
List<Message> findByConversationIdOrderBySentAtAsc(Long conversationId);
```

**Justificativa:**
Ordenar por `sentAt` garante que as mensagens apareçam na ordem cronológica real, independentemente de quando foram inseridas no banco. Mensagens fora de ordem (webhook atrasado, por exemplo) agora ficam na posição correta na thread.


---

## Bug 3 — `listConversations` não tem `@Transactional` (leitura inconsistente)

**Sintoma:**
Sob concorrência (dois atendentes, ou mensagens chegando durante a consulta), a lista de conversas pode exibir dados inconsistentes — por exemplo, uma conversa com `unreadCount: 0` mas com `lastMessagePreview` de uma mensagem que acabou de chegar, ou vice-versa.

**Causa raiz:**
O método `listConversations()` em `InboxService` (linha 62) faz múltiplas queries sem `@Transactional`: primeiro busca todas as conversas, depois para cada uma busca a última mensagem. Como não há boundary transacional, outra thread pode alterar os dados entre essas queries.

```java
// Sem @Transactional — cada query roda em transação isolada
public List<ConversationSummary> listConversations() {
    for (Conversation c : conversations.findAllByOrderByLastMessageAtDesc()) {
        Message last = messages.findFirstByConversationIdOrderBySentAtDesc(c.getId());
        // Entre essas duas queries, o estado pode ter mudado
    }
}
```

**Como foi corrigido:**
Adicionado `@Transactional(readOnly = true)` ao método `listConversations()`.

```java
@Transactional(readOnly = true)
public List<ConversationSummary> listConversations() {
```

**Justificativa:**
Com a anotação, todas as queries dentro do método compartilham a mesma transação e enxergam um snapshot consistente do banco. O `readOnly = true` ainda permite que o Hibernate otimize (sem dirty checking) e deixa claro que o método não altera dados.


---

## Bug 4 — `lastMessageAt` sobrescrito incondicionalmente no webhook inbound

**Sintoma:**
Quando chega uma mensagem via webhook com `sentAt` antigo (ex: mensagem atrasada de ontem), o `lastMessageAt` da conversa é atualizado para essa data antiga. A conversa "desce" na lista ordenada por última mensagem, como se a atividade mais recente fosse de ontem.

Reprodução: enviar um webhook com `sentAt` de uma semana atrás para uma conversa ativa → a conversa vai para o fim da lista.

**Causa raiz:**
Em `InboxService.ingest()` (linha 54), o `lastMessageAt` é sempre sobrescrito com o `sentAt` da mensagem que acabou de chegar, sem verificar se é mais recente que o valor atual:

```java
conversation.setLastMessageAt(message.getSentAt()); // sempre sobrescreve, mesmo se for mais antigo
```

Deveria comparar: se o novo `sentAt` for mais antigo que o `lastMessageAt` atual, não deve atualizar.

**Como foi corrigido:**
Adicionada verificação condicional antes de atualizar o `lastMessageAt`: só sobrescreve se o campo estiver nulo ou se o `sentAt` da nova mensagem for mais recente.

```java
if (conversation.getLastMessageAt() == null || message.getSentAt().isAfter(conversation.getLastMessageAt())) {
    conversation.setLastMessageAt(message.getSentAt());
}
```

**Justificativa:**
Mensagens podem chegar fora de ordem (webhook atrasado, reprocessamento). Sem a verificação, uma mensagem antiga sobrescreve o timestamp mais recente e a conversa perde sua posição na lista. Agora apenas mensagens efetivamente mais recentes atualizam o campo.


---

## Bug 5 — Mensagens INBOUND recebem `deliveryStatus: SENT`

**Sintoma:**
Todas as mensagens recebidas (inbound) chegam com `deliveryStatus: "SENT"`, o que é semanticamente incorreto. O frontend que usa esse campo para mostrar ícones de status (✓ enviada, ✗ falhou) acaba exibindo indicador de entrega em mensagens do contato — onde não faz sentido.

**Causa raiz:**
Em `InboxService.ingest()` (linha 50), o status é forçado como `SENT` para mensagens inbound:

```java
message.setDeliveryStatus(DeliveryStatus.SENT);
```

O conceito de `deliveryStatus` (PENDING → SENT → FAILED) é exclusivo de mensagens **outbound** (enviadas pelo atendente). Para mensagens inbound, esse campo deveria ser `null` — a mensagem já *chegou*, não há "status de entrega" a acompanhar.

O seed em `OmniApplication.seedInbound()` (linha 73) repete o mesmo erro.

**Como foi corrigido:**
Removida a linha `message.setDeliveryStatus(DeliveryStatus.SENT)` tanto em `InboxService.ingest()` quanto em `OmniApplication.seedInbound()`. O campo fica `null` para mensagens inbound.

**Justificativa:**
`deliveryStatus` rastreia se a mensagem do atendente chegou ao provedor (PENDING → SENT / FAILED). Para mensagens inbound, esse conceito não existe — a mensagem já foi recebida. Manter `null` permite que o frontend distinga corretamente: só exibir indicadores de entrega em mensagens outbound.


---

## Bug 6 — N+1 queries na listagem de conversas

**Sintoma:**
A cada chamada de `GET /api/conversations`, o backend executa 1 query para buscar as conversas + 1 query por conversa para buscar a última mensagem. Com 3 conversas são 4 queries; com 100 conversas seriam 101 queries. O tempo de resposta cresce linearmente, e os logs do Hibernate mostram dezenas de SELECTs repetitivos.

**Causa raiz:**
Em `InboxService.listConversations()` (linhas 63–71), para cada conversa retornada pelo `findAllByOrderByLastMessageAtDesc()`, é feita uma chamada separada a `findFirstByConversationIdOrderBySentAtDesc()`:

```java
for (Conversation c : conversations.findAllByOrderByLastMessageAtDesc()) {
    Message last = messages.findFirstByConversationIdOrderBySentAtDesc(c.getId());
    // ↑ uma query por conversa = N+1
}
```

Isso é o clássico problema N+1 do JPA. A solução envolve trazer a última mensagem junto com a conversa em uma única query (JOIN ou subquery), ou usar `@EntityGraph` / `@Query` customizada.

**Como foi corrigido:**
Adicionado um método `findLatestMessagePerConversation()` com `@Query` JPQL no `MessageRepository`, que busca a última mensagem de cada conversa em uma única query via subquery `MAX(sentAt)`. No service, o resultado é carregado em um `Map<Long, Message>` para lookup O(1).

```java
// Repositories.java
@Query("SELECT m FROM Message m WHERE m.sentAt = " +
       "(SELECT MAX(m2.sentAt) FROM Message m2 WHERE m2.conversationId = m.conversationId)")
List<Message> findLatestMessagePerConversation();

// InboxService.java
Map<Long, Message> lastMessages = new HashMap<>();
for (Message m : messages.findLatestMessagePerConversation()) {
    lastMessages.put(m.getConversationId(), m);
}
```

**Justificativa:**
Agora são apenas 2 queries fixas (conversas + últimas mensagens), independente do número de conversas. O `Map` garante lookup constante. A performance escala sem degradar.
