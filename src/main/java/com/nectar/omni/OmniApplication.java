package com.nectar.omni;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@SpringBootApplication
public class OmniApplication {

    public static void main(String[] args) {
        SpringApplication.run(OmniApplication.class, args);
    }

    /** Libera CORS para o front de desenvolvimento (Vite roda em 5173 por padrao). */
    @Bean
    WebMvcConfigurer corsConfig() {
        return new WebMvcConfigurer() {
            @Override
            public void addCorsMappings(CorsRegistry registry) {
                registry.addMapping("/**")
                        .allowedOrigins("http://localhost:5173", "http://localhost:3000")
                        .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS");
            }
        };
    }

    /** Popula o banco em memoria com conversas de exemplo. */
    @Bean
    CommandLineRunner seed(ConversationRepository conversations, MessageRepository messages) {
        return args -> {
            Instant base = Instant.now().minus(2, ChronoUnit.HOURS);

            Conversation c1 = conversations.save(new Conversation("zap", "loja-oficial", "+5511999998888", "Maria Souza"));
            seedInbound(messages, c1, "evt-1001", "Oi, meu pedido nao chegou", base);
            seedInbound(messages, c1, "evt-1002", "Ja faz uma semana", base.plus(5, ChronoUnit.MINUTES));
            seedInbound(messages, c1, "evt-1003", "Podem verificar?", base.plus(10, ChronoUnit.MINUTES));
            seedInbound(messages, c1, "evt-1004", "numero do pedido: 4421", base.plus(2, ChronoUnit.MINUTES));
            c1.setUnreadCount(4);
            c1.setLastMessageAt(base.plus(10, ChronoUnit.MINUTES));
            conversations.save(c1);

            Conversation c2 = conversations.save(new Conversation("gram", "loja-oficial", "@joao.lima", "Joao Lima"));
            seedInbound(messages, c2, "evt-2001", "alguem ai?", base.plus(20, ChronoUnit.MINUTES));
            seedInbound(messages, c2, "evt-2002", "quero trocar um produto", base.plus(22, ChronoUnit.MINUTES));
            c2.setUnreadCount(2);
            c2.setLastMessageAt(base.plus(22, ChronoUnit.MINUTES));
            conversations.save(c2);

            Conversation c3 = conversations.save(new Conversation("zap", "suporte", "+5521988887777", "Carla Dias"));
            seedInbound(messages, c3, "evt-3001", "Bom dia!", base.plus(30, ChronoUnit.MINUTES));
            seedOutbound(messages, c3, "Bom dia, Carla! Como posso ajudar?", base.plus(31, ChronoUnit.MINUTES));
            seedInbound(messages, c3, "evt-3002", "Queria a segunda via do boleto", base.plus(33, ChronoUnit.MINUTES));
            c3.setUnreadCount(1);
            c3.setLastMessageAt(base.plus(33, ChronoUnit.MINUTES));
            conversations.save(c3);
        };
    }

    private void seedInbound(MessageRepository messages, Conversation c, String externalId, String text, Instant sentAt) {
        Message m = new Message();
        m.setExternalId(externalId);
        m.setConversationId(c.getId());
        m.setDirection(Direction.INBOUND);
        m.setText(text);
        m.setSentAt(sentAt);
        m.setReceivedAt(Instant.now());
        // deliveryStatus nulo para inbound
        messages.save(m);
    }

    private void seedOutbound(MessageRepository messages, Conversation c, String text, Instant sentAt) {
        Message m = new Message();
        m.setConversationId(c.getId());
        m.setDirection(Direction.OUTBOUND);
        m.setText(text);
        m.setSentAt(sentAt);
        m.setReceivedAt(sentAt);
        m.setDeliveryStatus(DeliveryStatus.SENT);
        messages.save(m);
    }
}
