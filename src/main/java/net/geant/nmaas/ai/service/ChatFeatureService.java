package net.geant.nmaas.mcp.service;

import lombok.RequiredArgsConstructor;
import net.geant.nmaas.mcp.exception.ChatFeatureDisabledException;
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
}
