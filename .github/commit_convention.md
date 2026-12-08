# Convention de commits — SmartCampus (SC-84)

## Format

```
<type>(SC-XX): <description courte en impératif>
```

### Exemples

```
feat(SC-15): ajouter attribution automatique du rôle selon le domaine email
fix(SC-19): corriger le seuil de verrouillage à 5 échecs
docs(SC-79): mettre à jour Swagger avec les nouveaux endpoints
test(SC-37): ajouter tests unitaires RoomService transitions de statut
refactor(SC-36): extraire extractRole() dans RoomController
ci(SC-83): corriger chemin target dans Jenkinsfile après déplacement backend/
```

## Types autorisés

| Type | Usage |
|---|---|
| `feat` | Nouvelle fonctionnalité |
| `fix` | Correction de bug |
| `docs` | Documentation uniquement |
| `test` | Ajout ou modification de tests |
| `refactor` | Refactoring sans changement fonctionnel |
| `ci` | Modifications Jenkins, Docker, GitHub Actions |
| `chore` | Maintenance (dépendances, configuration) |
| `style` | Formatage, espaces (sans impact logique) |

## Nommage des branches

```
feature/SC-XX-description-courte
fix/SC-XX-description-courte
docs/SC-XX-description
```

### Exemples

```
feature/SC-21-24-26-28-30-32-34-36-37-room-management
fix/SC-19-verrouillage-temporaire
docs/SC-79-swagger-endpoints
```

## Règles

1. La description est en **minuscules**, en **français**, à l'**impératif**
2. Pas de point final
3. Max 72 caractères sur la première ligne
4. Corps du message optionnel (séparé par une ligne vide) pour expliquer le *pourquoi*
5. **Jamais** de secret (mot de passe, clé JWT) dans un commit
