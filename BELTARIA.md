# packetevents — fork Beltaria

Ce fork de [packetevents](https://github.com/retrooper/packetevents) (bibliothèque de paquets utilisée par Grim et
d'autres plugins) tourne sur factions et hub (BeltariaSpigot 1.8.8, `network-compression-threshold=-1`). Il part du tag
upstream **v2.14.0** ; la branche `beltaria` ne reprend pas les versions 2.15.x.

## Ce qui change

- **Moins de charge mémoire sur le thread principal.** Sur un serveur sans Paper et sans compression réseau, upstream
  copiait toute la liste des handlers du réseau à chaque paquet envoyé (23,6 % des allocations mesurées sur factions).
  Le fork ne copie plus rien tant qu'aucun handler de compression n'existe ; le comportement avec compression activée
  est inchangé.

## Ce que les administrateurs doivent savoir

- Aucune action requise : remplacer `packetevents-spigot-2.14.0.jar` par `packetevents-spigot-2.14.0-beltaria.1.jar`.
- L'API de version (`getVersion()`) renvoie toujours `2.14.0` ; `plugin.yml` et le log de démarrage affichent `2.14.0-beltaria.1`.

## Versions

| Version | Changement |
|---|---|
| `2.14.0-beltaria.1` | Plus de copie du pipeline réseau à chaque paquet sans compression |
