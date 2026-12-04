# Imagem do modo serviço (ADR-027, item 4): ghcr.io/integrall-tech/archboard-server.
# Só copia artefatos já construídos (o jar do archboard-server e o dist de web/archboard-web), montados em
# target/imagem por scripts/montar-imagem.sh. O JRE da Temurin é exceção de plataforma (ADR-017, adendo de 04/12/2026).
FROM eclipse-temurin:21-jre-noble

LABEL org.opencontainers.image.title="archboard-server" \
      org.opencontainers.image.description="ArchBoard em modo serviço: API, aplicação web e migrações" \
      org.opencontainers.image.source="https://github.com/integrall-tech/archboard" \
      org.opencontainers.image.licenses="Apache-2.0"

# Usuário sem privilégios; nada é gravado na imagem (os dados ficam no Postgres).
RUN groupadd --system archboard && useradd --system --gid archboard --home-dir /app --shell /usr/sbin/nologin archboard
WORKDIR /app
COPY --chown=root:root archboard-server.jar /app/archboard-server.jar
COPY --chown=root:root web/ /app/web/
COPY --chown=root:root LICENSE NOTICE THIRD_PARTY.md /app/

ENV ARCHBOARD_WEB_DIR=/app/web \
    PORT=8080 \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
USER archboard

# Saúde pelo Actuator, sem curl na imagem: bash abre a conexão.
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/${PORT} && printf "GET /actuator/health HTTP/1.0\r\nHost: localhost\r\n\r\n" >&3 && grep -q "\"UP\"" <&3'

ENTRYPOINT ["java", "-jar", "/app/archboard-server.jar"]
