package tech.integrall.archboard.jpa;

import java.util.List;
import java.util.Optional;
import tech.integrall.archboard.core.dados.conexao.ConnectionKind;
import tech.integrall.archboard.core.dados.conexao.ConnectionStore;
import tech.integrall.archboard.core.dados.conexao.StoredConnection;
import tech.integrall.archboard.core.seguranca.EncryptedSecret;
import tech.integrall.archboard.jpa.entidade.ConnectionEntity;
import tech.integrall.archboard.jpa.entidade.TenantKeyed;

/** {@link ConnectionStore} padrão, na tabela {@code connection}. A senha só entra e sai cifrada. */
public final class JpaConnectionStore implements ConnectionStore {

    private final ArchBoardPersistence persistence;

    public JpaConnectionStore(ArchBoardPersistence persistence) {
        this.persistence = persistence;
    }

    @Override
    public Optional<StoredConnection> find(String tenantId, String key) {
        return persistence.inTransaction(em -> Optional.ofNullable(em.find(ConnectionEntity.class, new TenantKeyed(tenantId, key)))
                .map(JpaConnectionStore::toRecord));
    }

    @Override
    public List<StoredConnection> list(String tenantId) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select c from ConnectionEntity c where c.tenantId = :t order by c.key", ConnectionEntity.class)
                .setParameter("t", tenantId).getResultStream().map(JpaConnectionStore::toRecord).toList());
    }

    @Override
    public void save(String tenantId, StoredConnection c) {
        persistence.runInTransaction(em -> {
            ConnectionEntity e = em.find(ConnectionEntity.class, new TenantKeyed(tenantId, c.key()));
            boolean novo = e == null;
            if (novo) {
                e = new ConnectionEntity();
                e.tenantId = tenantId;
                e.key = c.key();
            }
            e.kind = c.kind().value();
            e.url = c.url();
            e.username = c.username();
            e.secretName = c.secretName();
            e.secretKeyId = c.secret() == null ? null : c.secret().keyId();
            e.secretCiphertext = c.secret() == null ? null : c.secret().ciphertext();
            e.updatedAt = c.updatedAt();
            e.updatedBy = c.updatedBy();
            if (novo) {
                em.persist(e);
            }
        });
    }

    @Override
    public boolean delete(String tenantId, String key) {
        return persistence.inTransaction(em -> em.createQuery(
                        "delete from ConnectionEntity c where c.tenantId = :t and c.key = :k")
                .setParameter("t", tenantId).setParameter("k", key).executeUpdate() > 0);
    }

    private static StoredConnection toRecord(ConnectionEntity e) {
        EncryptedSecret secret = e.secretKeyId == null ? null : new EncryptedSecret(e.secretKeyId, e.secretCiphertext);
        ConnectionKind kind = ConnectionKind.of(e.kind).orElseThrow(() -> new IllegalStateException("kind " + e.kind));
        return new StoredConnection(e.key, kind, e.url, e.username, e.secretName, secret, e.updatedAt, e.updatedBy);
    }
}
