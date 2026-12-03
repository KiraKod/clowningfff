# Clown Boss – mod Fabric 1.21.1

**Le Clown aux Quatre Visages** : clown filiforme et inquiétant, 4 têtes masquées (Joie, Colère, Tristesse, Folie),
une tête différente = un pattern d'attaque différent. Toutes les ~16 s la tête tourne pour changer d'expression.

## Obtenir le .jar (sans rien installer)
1. Crée un dépôt GitHub (gratuit), puis envoie-y TOUT le contenu de ce dossier
   (y compris le dossier caché `.github`). Astuce : "Add file > Upload files" accepte le glisser-déposer.
2. Onglet **Actions** > "Build mod jar" (il se lance tout seul à l'upload, ~2-3 min).
3. Clique sur la dernière exécution > section **Artifacts** > télécharge `clown-boss-jar` > dézippe : `clown-boss-1.0.0.jar`.

## Modrinth / launcher
Profil **Fabric 1.21.1** + **Fabric API** obligatoire, puis glisse le .jar dans le dossier `mods`.
Test : `/summon clownmod:clown_boss` ou l'œuf d'apparition.

## Compiler soi-même
JDK 21 puis `gradle build` (ou copie `src/` dans le template https://fabricmc.net/develop/template).
Si une version n'existe plus, ajuste `gradle.properties`.
