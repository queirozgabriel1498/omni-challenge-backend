# Omni Challenge — Backend

API de apoio ao desafio técnico. Backend de uma plataforma de atendimento (simplificado): mensagens chegam por webhook, são agrupadas em conversas e o atendente responde.

Trate-o como um código de produção que você **herdou de outro time**: você vai consumi-lo no front e dar manutenção nele.

## Requisitos

- Java 17+
- Maven 3.9+ (ou o wrapper da sua IDE)

## Como rodar

```bash
mvn spring-boot:run
```

Sobe em `http://localhost:8080`. Banco H2 em memória, recriado a cada boot, já com dados de exemplo.

- Console do H2: `http://localhost:8080/h2-console` (JDBC URL `jdbc:h2:mem:omni`, user `sa`, sem senha).

## API

`GET /api/conversations` — lista conversas (ordenadas pela última mensagem), com prévia e não-lidas.

`GET /api/conversations/{id}/messages` — mensagens da conversa. Abrir zera o contador de não-lidas.

`POST /api/conversations/{id}/messages` — envia resposta do atendente. Passa por um provedor de saída simulado.
```json
{ "text": "Olá! Vou verificar agora." }
```

`POST /api/webhooks/inbound` — simula uma mensagem recebida chegando. Use para injetar mensagens enquanto desenvolve.
```json
{
  "provider": "zap",
  "externalId": "evt-9001",
  "channelAccount": "loja-oficial",
  "contactIdentity": "+5511999998888",
  "contactName": "Maria Souza",
  "text": "Oi de novo",
  "sentAt": "2026-06-01T14:32:05Z"
}
```

Veja `requests.http` para exemplos prontos.

## Estrutura

```
OmniApplication.java   main, CORS e carga de dados de exemplo
Model.java             entidades (Conversation, Message) e enums
Repositories.java      repositorios Spring Data
Dtos.java              objetos de entrada/saida da API
InboxService.java      regras: ingestao, envio, consultas (+ ProviderClient mock)
InboxController.java   endpoints REST
```
