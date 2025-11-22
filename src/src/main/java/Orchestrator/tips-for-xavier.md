# Configuration Manuelle Anki & MQTT

Ce document résume la procédure de configuration manuelle testée pour établir la communication entre le programme, les véhicules Anki et le service d'urgence via MQTT.

## 1. Découverte des Hôtes (Discovery)

Lancer la découverte pour identifier les hôtes disponibles sur le réseau.

* **Topic :** `Anki/Hosts/U/I`
* **Payload :**
    ```json
    {
      "type": "discover",
      "payload": {
        "value": true
      }
    }
    ```

## 2. Connexion des Véhicules

Une fois les hôtes trouvés, il faut connecter le ou les véhicules.

* **Topic (Véhicule spécifique) :** `Anki/Vehicles/U/<ID_DU_VEHICULE>/I/`
* **Topic (Tous les véhicules) :** `Anki/Vehicles/U/I/`
* **Payload :**
    ```json
    {
      "type": "connect",
      "payload": {
        "value": true
      }
    }
    ```

## 3. Abonnement des Véhicules aux Topics d'Urgence

Il est nécessaire de dire aux véhicules d'écouter (s'abonner) aux topics publiés par l'Emergency Service.

### Types d'événements
1.  **Événements normaux :** `speed`, `lane`, `lights`
2.  **Arrêts d'urgence :** `speed`, `lights` uniquement

### Commande d'abonnement (Exemple pour la vitesse)

* **Action :** Envoyer cette commande au véhicule pour qu'il s'abonne au flux de vitesse du contrôleur.
* **Payload :**
    ```json
    {
      "type": "speedSubscription",
      "payload": {
        "topic": "EmergencyService/RemoteControl/GroupD/E/vehicles/speed/",
        "subscribe": true
      }
    }
    ```
Indépendement de s'il s'agit d'event normal ou d'urgence le type est le même.
> **⚠️ Attention au Trailing Slash :**
> Le chemin du topic est **sensible à la casse et au format exact**.
> `.../speed/` **n'est pas égal à** `.../speed`.
> Vérifier impérativement dans le code d'Edison comment les événements sont publiés pour correspondre exactement.

## 4. Configuration de l'Emergency Service

Le service d'urgence doit écouter les commandes venant de la télécommande (Remote Control).
*Note : Ce service ne semble pas supporter le format JSON, il faut envoyer les données en format texte brut/clé-valeur.*

* **Topic cible :** (Configuration du service)
* **Contenu du message :**
    ```text
    topic: RemoteControl/GroupD/E/vehicles/#
    subscribe: true
    ```
  ```java
client.subscribe("Anki/Hosts/+/+/E/vehicle/discovered/#", 1);
private final Set<String> initializedVehicles = new HashSet<>();
if (topic.startsWith("Anki/Hosts/") && topic.contains("/E/vehicle/discovered/")) {
String[] parts = topic.split("/");
String vehicleId = parts[parts.length - 1];
if (initializedVehicles.contains(vehicleId))
initializedVehicles.add(vehicleId);



  ```