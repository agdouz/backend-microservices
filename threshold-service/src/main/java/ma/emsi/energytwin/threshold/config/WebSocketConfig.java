package ma.emsi.energytwin.threshold.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import ma.emsi.energytwin.common.security.JwtTokenUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final JwtTokenUtil jwt;

    public WebSocketConfig(JwtTokenUtil jwt) {
        this.jwt = jwt;
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws/alerts")
                .setAllowedOriginPatterns("http://localhost:3000", "http://localhost:5173", "*");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (accessor != null && StompCommand.CONNECT.equals(accessor.getCommand())) {
                    String auth = accessor.getFirstNativeHeader("Authorization");
                    if (auth == null) {
                        auth = accessor.getFirstNativeHeader("authorization");
                    }
                    if (auth == null || !auth.startsWith("Bearer ")) {
                        throw new AccessDeniedException("Missing bearer token in STOMP CONNECT");
                    }
                    try {
                        Claims claims = jwt.parse(auth.substring(7));
                        var authorities = JwtTokenUtil.roles(claims).stream()
                                .map(r -> new SimpleGrantedAuthority("ROLE_" + r))
                                .toList();
                        accessor.setUser(new UsernamePasswordAuthenticationToken(claims.getSubject(), null, authorities));
                    } catch (JwtException | IllegalArgumentException e) {
                        throw new AccessDeniedException("Invalid or expired JWT in STOMP CONNECT");
                    }
                }
                return message;
            }
        });
    }
}

