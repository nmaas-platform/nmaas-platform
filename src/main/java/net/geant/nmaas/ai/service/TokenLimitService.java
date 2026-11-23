package net.geant.nmaas.mcp.service;

import lombok.extern.slf4j.Slf4j;
import net.geant.nmaas.mcp.exception.TokenLimitExceeded;
import net.geant.nmaas.mcp.model.UserTokenUsage;
import net.geant.nmaas.mcp.repository.UserTokenUsageRepository;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
@Service
@Slf4j
public class TokenLimitService {

    private static final long DAILY_LIMIT = 8_000_000;

    private final UserTokenUsageRepository repo;
    private final UserService userService;

    public TokenLimitService(UserTokenUsageRepository repo, UserService userService) {
        this.repo = repo;
        this.userService = userService;
    }

    public static long getDailyLimit() {
        return DAILY_LIMIT;
    }

    public void checkLimit(String username) throws TokenLimitExceeded {
        User user = userService.findByUsername(username).orElseThrow();
        var usage = repo.findByUserIdAndDate(user.getId(), LocalDate.now())
                .orElse(new UserTokenUsage(user, LocalDate.now(), 0));

        if (usage.getTokensUsed() >= DAILY_LIMIT) {
            throw new TokenLimitExceeded(
                    "Dzienny limit tokenów wyczerpany. Spróbuj ponownie jutro.");
        }
    }

    public long getCurrentUsage(String username) {
        User user = userService.findByUsername(username).orElseThrow();
        return repo.findByUserIdAndDate(user.getId(), LocalDate.now())
                .map(UserTokenUsage::getTokensUsed)
                .orElse(0L);
    }

    @Transactional
    public long recordUsage(String username, long tokens) {  // ZMIENIONY typ zwracany: void -> long
        User user = userService.findByUsername(username).orElseThrow();
        UserTokenUsage usage = repo.findByUserIdAndDate(user.getId(), LocalDate.now())
                .orElseGet(() -> repo.save(new UserTokenUsage(user, LocalDate.now(), 0)));
        usage.setTokensUsed(usage.getTokensUsed() + tokens);
        return usage.getTokensUsed(); // zwracamy nową sumę, przyda się w kontrolerze
    }
}