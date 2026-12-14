package net.geant.nmaas.ai.service;

import lombok.RequiredArgsConstructor;
import net.geant.nmaas.ai.exception.ChatFeatureDisabledException;
import net.geant.nmaas.ai.exception.UserMcpFeatureDisabledException;
import net.geant.nmaas.portal.service.ConfigurationManager;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ChatFeatureService {

    private final ConfigurationManager configurationManager;

    /**
     * Fails when the chat feature is switched off platform-wide
     * (portal.config.chatEnabled / portal configuration).
     */
    public void assertChatEnabled() {
        if (!configurationManager.isChatEnabled()) {
            throw new ChatFeatureDisabledException("Chat feature is disabled");
        }
    }

    /**
     * Fails when the per-user MCP servers feature is switched off
     * platform-wide (portal configuration).
     */
    public void assertUserMcpEnabled() {
        if (!configurationManager.isUserMcpEnabled()) {
            throw new UserMcpFeatureDisabledException("User MCP servers feature is disabled");
        }
    }
}
