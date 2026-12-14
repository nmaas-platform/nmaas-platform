package net.geant.nmaas.ai.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
import net.geant.nmaas.portal.persistence.entity.User;

import java.time.LocalDateTime;

/**
 * Personal MCP server of a single platform user, attached to the chat
 * assistant. authToken is stored encrypted (AES-GCM). A user may store
 * any number of servers; the platform-wide limit only constrains how
 * many of them may be enabled at once.
 */
@Entity
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@Table(
        name = "user_mcp_server",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "name"})
)
public class UserMcpServer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 64)
    private String name;

    @Column(length = 255)
    private String description;

    @Column(name = "server_url", nullable = false, length = 512)
    private String url;

    /**
     * Encrypted bearer token (nullable).
     */
    @Column(name = "auth_token", columnDefinition = "TEXT")
    private String authToken;

    @Column(name = "skip_tls_verification", nullable = false)
    private boolean skipTlsVerification;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

}
