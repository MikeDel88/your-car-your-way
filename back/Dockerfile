# Etape de build : compile le jar avec Maven, sans garder l'image Maven/JDK complete dans l'image finale
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
# Telecharge les dependances a part pour profiter du cache Docker tant que pom.xml ne change pas
RUN mvn dependency:go-offline
COPY src ./src
RUN mvn package -DskipTests

# Etape finale : uniquement le JRE + le jar compile
FROM eclipse-temurin:21-jre
WORKDIR /app
# Utilisateur non root dedie, pour ne pas executer l'application avec les privileges root du conteneur
RUN addgroup --system spring && adduser --system --ingroup spring spring
COPY --from=build /app/target/*.jar app.jar
RUN chown spring:spring app.jar
USER spring
ENTRYPOINT ["java", "-jar", "app.jar"]
