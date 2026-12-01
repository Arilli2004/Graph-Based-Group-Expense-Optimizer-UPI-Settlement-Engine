package com.splitgraph.config;

import com.splitgraph.exception.ForbiddenException;
import com.splitgraph.exception.UnauthorizedException;
import com.splitgraph.security.CustomUserDetailsService;
import com.splitgraph.security.GroupAuthorizationService;
import com.splitgraph.security.JwtService;
import com.splitgraph.security.TokenRevocationService;
import com.splitgraph.security.UserPrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private static final Pattern GROUP_TOPIC_PATTERN = Pattern.compile("^/topic/groups/(\\d+)(?:/.*)?$");

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;
    private final GroupAuthorizationService groupAuthorizationService;
    private final TokenRevocationService tokenRevocationService;
    private final SplitGraphProperties properties;

    public WebSocketConfig(JwtService jwtService,
                           CustomUserDetailsService userDetailsService,
                           GroupAuthorizationService groupAuthorizationService,
                           TokenRevocationService tokenRevocationService,
                           SplitGraphProperties properties) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.groupAuthorizationService = groupAuthorizationService;
        this.tokenRevocationService = tokenRevocationService;
        this.properties = properties;
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        String[] origins = properties.getSecurity().getAllowedOrigins().toArray(String[]::new);
        registry.addEndpoint("/ws")
                .setAllowedOrigins(origins)
                .withSockJS();
        registry.addEndpoint("/ws")
                .setAllowedOrigins(origins);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (accessor == null) {
                    return message;
                }

                if (StompCommand.CONNECT.equals(accessor.getCommand())) {
                    String authHeader = accessor.getFirstNativeHeader("Authorization");
                    if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                        throw new UnauthorizedException("Missing Bearer token for WebSocket connection");
                    }
                    String token = authHeader.substring(7).trim();
                    try {
                        Claims claims = jwtService.parseAndValidate(token);
                        if (tokenRevocationService.isRevoked(claims.getId())) {
                            throw new UnauthorizedException("Revoked JWT for WebSocket connection");
                        }
                        UserPrincipal principal = (UserPrincipal) userDetailsService.loadUserByUsername(claims.getSubject());
                        if (!principal.isEnabled() || !principal.isAccountNonLocked()) {
                            throw new UnauthorizedException("Account disabled for WebSocket connection");
                        }
                        UsernamePasswordAuthenticationToken auth =
                                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
                        accessor.setUser(auth);
                    } catch (JwtException ex) {
                        throw new UnauthorizedException("Invalid JWT for WebSocket connection");
                    }
                } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
                    String destination = accessor.getDestination();
                    if (destination != null) {
                        Matcher matcher = GROUP_TOPIC_PATTERN.matcher(destination);
                        if (matcher.matches()) {
                            if (!(accessor.getUser() instanceof UsernamePasswordAuthenticationToken auth)
                                    || !(auth.getPrincipal() instanceof UserPrincipal principal)) {
                                throw new UnauthorizedException("Unauthenticated WebSocket subscription");
                            }
                            long groupId = Long.parseLong(matcher.group(1));
                            if (!groupAuthorizationService.isMember(groupId, principal.getId())) {
                                throw new ForbiddenException("Cannot subscribe to group " + groupId + " updates");
                            }
                        }
                    }
                }
                return message;
            }
        });
    }
}
