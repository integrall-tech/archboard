package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Dataset da plataforma: sem tenant. */
@Entity
@Table(name = "platform_dataset")
public class PlatformDatasetEntity {

    @Id
    @Column(name = "key", nullable = false, length = 100)
    public String key;

    @Column(name = "definition", nullable = false, columnDefinition = "text")
    public String definition;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;

    @Column(name = "updated_by", nullable = false, length = 200)
    public String updatedBy;
}
