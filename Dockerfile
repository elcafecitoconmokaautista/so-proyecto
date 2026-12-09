# Semana 3 extra: el servidor de FarmaciaYa en un contenedor
FROM eclipse-temurin:21-jdk
WORKDIR /app
COPY src/ /app/src/
COPY datos/ /app/datos/
RUN javac src/*.java
CMD ["java", "-cp", "src", "ServidorPedidos"]
