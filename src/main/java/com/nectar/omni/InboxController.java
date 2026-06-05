package com.nectar.omni;

import com.nectar.omni.Dtos.ConversationSummary;
import com.nectar.omni.Dtos.InboundRequest;
import com.nectar.omni.Dtos.MessageView;
import com.nectar.omni.Dtos.SendReplyRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
class InboxController {

    private final InboxService service;

    InboxController(InboxService service) {
        this.service = service;
    }

    @GetMapping("/conversations")
    List<ConversationSummary> conversations() {
        return service.listConversations();
    }

    @GetMapping("/conversations/{id}/messages")
    List<MessageView> messages(@PathVariable Long id) {
        return service.getMessages(id);
    }

    @PostMapping("/conversations/{id}/messages")
    MessageView reply(@PathVariable Long id, @Valid @RequestBody SendReplyRequest req) {
        return service.sendReply(id, req.text());
    }

    /** Simula o provedor entregando uma mensagem recebida. */
    @PostMapping("/webhooks/inbound")
    MessageView inbound(@RequestBody InboundRequest req) {
        return service.ingest(req);
    }
}
