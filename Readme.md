# JProgressQuest

Une conversion Java 23 + JavaFX du célèbre jeu satirique "Progress Quest" originalement développé en Delphi, puis porté en JavaScript.

Delphi :     https://bitbucket.org/grumdrig/pq/src/pq6/ 

JavaScript : http://progressquest.com/play/

Je suis parti de la version JavaScript.

![Java](https://img.shields.io/badge/Java-23-orange?style=flat-square&logo=java)
![JavaFX](https://img.shields.io/badge/JavaFX-17-blue?style=flat-square)
![Maven](https://img.shields.io/badge/Maven-3.8+-green?style=flat-square&logo=apache-maven)
![License](https://img.shields.io/badge/License-NCSA-yellow?style=flat-square)

## 📖 Description

JProgressQuest est un "zero-player game" où vous créez un personnage RPG qui progresse automatiquement sans aucune intervention du joueur. Le jeu parodie les mécaniques des MMORPG traditionnels en automatisant complètement l'expérience de jeu.

### Fonctionnalités

- ✨ **Génération automatique** de personnages avec races et classes
- 🎯 **Progression automatique** avec combats, quêtes et montées de niveau
- 🎒 **Système d'équipement** et d'inventaire dynamique
- 📜 **Système de sorts** avec progression
- 🏆 **Quêtes procédurales** et développement d'intrigue
- 💾 **Sauvegarde/chargement** avec gestion des sauvegardes multiples
- 🎨 **Interface moderne** avec JavaFX et CSS personnalisé
- 🧵 **Multithread & multi-onglets (v1.0.3)** : chargement et exécution parallèle de plusieurs personnages dans des threads séparés, et création de nouveaux héros sans interrompre les parties en cours
- 🌓 **Support thème sombre** et options d'accessibilité

### Notes de version

- **v1.0.3** : Mise en place de la gestion du multithread (un thread dédié par personnage actif, onglets parallèles dans l'interface, création/chargement sans arrêt des jeux en cours).
- **v1.0.2** : Mise en place du jeu en ligne.
- **v1.0.1** : Modification des prix et du niveau de log.

## 🚀 Démarrage rapide

### Prérequis

- **Java 23** ou supérieur (LTS recommandé)
- **Maven 3.8** ou supérieur
- **JavaFX 24** (inclus dans les dépendances Maven) (fonctionnait avec la 17)

### Installation

```bash
# Cloner le repository
git clone https://github.com/GReboute/JProgressQuest.git
cd JProgressQuest

# Compilation avec Maven
mvn clean compile

# Création de l'image JLink (runtime personnalisé)
mvn clean javafx:jlink

# Création d'un installeur natif (après javafx:jlink)
# Windows (nécessite WiX Toolset) :
jpackage --type msi --runtime-image target/jlink/jprogressquest --module com.jprogressquest/com.JProgressQuest.JProgressQuestApplication --name JProgressQuest --app-version 1.0.2 --dest target/installer

# macOS :
jpackage --type dmg --runtime-image target/jlink/jprogressquest --module com.jprogressquest/com.JProgressQuest.JProgressQuestApplication --name JProgressQuest --app-version 1.0.2 --dest target/installer

# Linux :
jpackage --type deb --runtime-image target/jlink/jprogressquest --module com.jprogressquest/com.JProgressQuest.JProgressQuestApplication --name JProgressQuest --app-version 1.0.2 --dest target/installer

# Ou création d'un JAR exécutable (pour votre architecture car inclu JavaFX)
mvn clean package -Djavafx.platform=$(uname -sm | tr '[:upper:]' '[:lower:]'  | tr ' ' '-')

java -jar target/com.JProgressQuest-jprogressquest-1.0.3-linux-aarch64.jar
```

### Premier lancement

1. Cliquez sur **"Nouveau Jeu"** pour créer votre premier personnage
2. Entrez un nom pour votre héros
3. Cliquez sur **"Play"** pour commencer l'aventure automatique
4. Regardez votre personnage progresser sans rien faire !

## 🏗️ Architecture

Le projet utilise une architecture moderne Java 17+ avec les patterns suivants :

### Structure du projet

```
src/main/java/com/progressquest/
├── JProgressQuestApplication.java      # Point d'entrée
├── controller/                         # Contrôleurs JavaFX
│   ├── MainController.java
│   ├── RosterController.java
│   └── NewCharacterController.java
├── model/                             # Modèles de données
│   ├── Game.java                      # État principal du jeu
│   ├── Constants.java                 # Constantes du jeu
│   └── Character.java
├── service/                           # Logique métier
│   ├── GameService.java               # Moteur de jeu principal
│   ├── StorageService.java            # Sauvegarde/chargement
│   ├── RandomService.java             # Générateur aléatoire
│   └── NameGenerator.java             # Génération de noms
└── util/                             # Utilitaires
    ├── StringUtils.java               # Manipulation de chaînes
    └── MathUtils.java                 # Utilitaires mathématiques
```

### Technologies utilisées

- **Java 23** : Records, Pattern Matching, Text Blocks, Sealed Classes
- **JavaFX 24** : Interface utilisateur moderne et réactive
- **Jackson** : Sérialisation JSON pour les sauvegardes
- **SLF4J + Logback** : Système de logging professionnel
- **JUnit 5** : Tests unitaires avec les dernières fonctionnalités
- **Maven** : Gestion des dépendances et build

##
