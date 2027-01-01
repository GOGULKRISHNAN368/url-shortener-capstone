FROM apache/kafka:4.0.0 AS kafka
FROM eclipse-temurin:21-jre
COPY --from=kafka /opt/kafka /opt/kafka
COPY prepare.sh /prepare.sh
ENTRYPOINT ["bash","/prepare.sh"]
