package net.geant.nmaas.ai.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import net.geant.nmaas.api.dto.ai.LlmProviderDto;
import net.geant.nmaas.portal.persistence.entity.User;

import java.time.LocalDateTime;

/**
 * Personal LLM configuration of a single platform user.
 * apiKey and configJson are stored encrypted (AES-GCM).
 */
@Entity
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@Table(
        name = "user_llm_config",
        uniqueConstraints = @UniqueConstraint(columnNames = "user_id")
)
public class UserLlmConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private LlmProviderDto provider;

    @Column(name = "model_name", nullable = false)
    private String model;

    @Column(name = "base_url", length = 512)
    private String baseUrl;

    /**
     * Encrypted API key (nullable).
     */
    @Column(name = "api_key", columnDefinition = "TEXT")
    private String apiKey;

    /**
     * Encrypted JSON with provider-specific parameters (reserved for future providers).
     */
    @Column(name = "config_json", columnDefinition = "TEXT")
    private String configJson;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "skip_tls_verification", nullable = false)
    private boolean skipTlsVerification;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

}
