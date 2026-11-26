# Multi-stage Dockerfile - Validador ERP SOUL MV (CNAB 240/400 & Contábil Web v3.2.0)
# Stage 1: Compilação Java 8 e empacotamento do JAR oficial
FROM eclipse-temurin:8-jdk AS builder
WORKDIR /build

COPY *.java ./
COPY manifest.txt ./
COPY portal_index.html ./

RUN mkdir -p classes && \
    javac -encoding UTF-8 -d classes *.java && \
    cp portal_index.html classes/portal_index.html && \
    jar cfm Validador_ERP_SOUL_MV.jar manifest.txt -C classes .

# Stage 2: Runtime leve de Produção (Headless Server)
FROM eclipse-temurin:8-jre
WORKDIR /app

COPY --from=builder /build/Validador_ERP_SOUL_MV.jar ./Validador_ERP_SOUL_MV.jar
COPY portal_index.html ./portal_index.html
COPY manuais/ ./manuais/
COPY sql_layouts/ ./sql_layouts/
COPY dados_local/ ./dados_local/

RUN mkdir -p /app/dados_local/solicitacoes /app/dados_local/sugestoes

ENV PORT=8080
ENV DATA_DIR=/app/dados_local
EXPOSE 8080

CMD ["java", "-Djava.awt.headless=true", "-Dfile.encoding=UTF-8", "-jar", "Validador_ERP_SOUL_MV.jar", "--server"]
