# 🏪Frienda Tracker - Market 

[![Minecraft](https://img.shields.io/badge/Minecraft-1.20.11-brightgreen.svg)](https://minecraft.net)
[![Loader](https://img.shields.io/badge/Loader-Fabric-blue.svg)](#)
[![Database](https://img.shields.io/badge/Database-Supabase-emerald.svg)](https://supabase.com)
[![License](https://img.shields.io/badge/License-All%20Rights%20Reserved-red.svg)](LICENSE)

Un mod Minecraft (Fabric) conçu pour synchroniser en temps réel les données d'économie et de marché du serveur vers une base de données Supabase. 

Ce projet sert de pont entre le serveur Minecraft et le tableau de bord web **Frienda Tracker**, permettant de suivre les statistiques, les ventes et les annonces actives.

## ✨ Fonctionnalités

* **Surveillance des données (Watcher)** : Détecte et analyse en direct les changements sur le marché en jeu.
* **Synchronisation Supabase** : Envoie automatiquement les données vers Supabase via une API REST.
* **Modèles de données gérés** :
  * `ListingSnapshot` : Enregistre l'état des annonces actives sur le marché.
  * `SaleSnapshot` : Historique des objets vendus et des transactions.
* **Gestion d'état** : Suivi de l'état de la synchronisation (`SyncState`) pour éviter les pertes de données.

## 🛠️ Prérequis

* **Minecraft** : (Ajoute la version, ex: 1.20.1 ou 1.21)
* **Mod Loader** : Fabric
* **Java** : Java 17 ou 21 (selon ta version de Minecraft)
* Une base de données **Supabase** configurée pour recevoir les requêtes.

## ⚙️ Configuration

Pour que le mod puisse communiquer avec ton tableau de bord, tu devras configurer les accès à Supabase (URL et clé API). Ces informations sont gérées par le gestionnaire de configuration du mod.
*(N'oublie pas de ne jamais publier ta clé secrète Supabase sur GitHub !)*

## 🚀 Compilation (Build)

Si tu souhaites compiler le mod toi-même à partir du code source :

1. Clone le dépôt :
   ```bash
   git clone [https://github.com/TornadeTornade/Frienda-Tracker-Market.git](https://github.com/TornadeTornade/Frienda-Tracker-Market.git)
