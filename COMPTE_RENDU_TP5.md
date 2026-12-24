# TP5 – Automatisation des tests API et intégration continue : compte rendu

Ce document suit l'ordre du sujet. Les mesures proviennent d'exécutions réelles du 24/12/2026.

## Avancement

| Étape | Contenu | État |
|---|---|---|
| 1 | JUnit, Mockito | Fait |
| 2 | Surefire, JaCoCo, règle 5 | Fait |
| 3 | Contrat de l'API | Fait (tableau ci-dessous) |
| 4 | REST Assured, Failsafe, records | Fait |
| 5 | Nettoyage, jeton, API-02, API-03 | Fait |
| 6 | API-04 à API-08, schéma JSON (API-09) | Fait |
| 7 | Indépendance, journaux, tags | Fait, sauf la configuration « smoke » dans IntelliJ |
| 8 | GitHub Actions | Fait : pipeline vérifié sur [Bl-lh/tp5-tests](https://github.com/Bl-lh/tp5-tests/actions) |

## Commandes

| Commande | Ce qui est exécuté |
|---|---|
| `mvn clean test` | 16 tests unitaires |
| `mvn clean verify -DskipITs` | 16 tests unitaires + seuil JaCoCo |
| `mvn clean verify` | 16 tests unitaires + 10 tests API + seuil JaCoCo |
| `mvn clean verify -Psmoke` | 16 tests unitaires + 2 tests API smoke + seuil JaCoCo |
| `mvn clean verify "-Dit.test=BookingApiIT#shouldDeleteBooking"` | 16 tests unitaires + un seul scénario API |

---

## Étape 1 – Tests unitaires

**Q1. Rôle de `@ParameterizedTest` et `@CsvSource`, équivalent TestNG**

- `@ParameterizedTest` indique que la méthode est exécutée une fois par jeu de données.
- `@CsvSource` fournit ces jeux. Chaque ligne est découpée, et ses valeurs sont converties vers les paramètres de la méthode.
- Ensemble, elles séparent la **logique** du test (écrite une fois) des **données** (entrées et résultat attendu). C'est le Data-Driven Testing : ajouter un cas revient à ajouter une ligne.
- Équivalent TestNG : `@DataProvider` avec `@Test(dataProvider = "...")`.

**Q2. Pourquoi simuler `RoomRepository` et garder un vrai `PriceCalculator` ?**

- Une base réelle est lente, doit être installée et remplie, et peut tomber en panne. Le test échouerait alors pour une raison étrangère à `BookingService`.
- `PriceCalculator` est un calcul pur : rapide, déterministe, sans dépendance externe. Le simuler n'apporterait rien et masquerait une erreur d'intégration entre les deux classes.
- Oui, on peut isoler sans Mockito, car `RoomRepository` est une interface. Il suffit d'écrire un stub, par exemple `RoomRepository stub = id -> Optional.of(100);`. Mockito évite d'écrire ces classes à la main et ajoute la vérification des appels.

**Q3. `mock()`, `when()`, `thenReturn()`, `verify()`**

| Méthode | Rôle |
|---|---|
| `mock(X.class)` | crée un faux objet de type `X` |
| `when(appel)` | désigne l'appel dont on veut définir le comportement |
| `thenReturn(v)` | fixe la valeur renvoyée par cet appel |
| `verify(mock).m(...)` | vérifie que la méthode a été appelée (une fois par défaut) avec ces arguments |

`assertEquals()` vérifie un **résultat** ; `verify()` vérifie une **interaction**.

Exemple où l'assertion réussit et `verify` échoue : `quote()` appelle deux fois `findNightlyRate(42L)`. Le prix reste 630, donc `assertEquals` passe, mais `verify(repository).findNightlyRate(42L)` échoue car il attend un seul appel.

**Q4. Démarche et intérêt de simuler la panne**

- C'est le **TDD** : test qui échoue (Red), correction minimale de `BookingService` (Green), puis relance de tous les tests et amélioration éventuelle (Refactor).
- Avec `thenThrow()`, la panne est immédiate, reproductible et sans risque. Couper une vraie base serait lent, difficile à automatiser et gênerait les autres utilisateurs.

---

## Étape 2 – Couverture JaCoCo

**Calcul théorique.** Chaque condition simple a deux branches (vrai / faux). Avant la règle 5, `PriceCalculator` contient `nightlyRate <= 0`, `nights <= 0` et `nights >= 7`, soit 3 × 2 = **6 branches**. La règle 5 ajoute `nights > 30`, soit **8 branches**.

| Rapport | Branches couvertes | Taux | Build |
|---|---|---|---|
| 1. Avant la règle 5 (valeur théorique) | 6 / 6 | 100 % | succès |
| 2. Règle 5 ajoutée, sans test dédié (mesuré) | 7 / 8 | 87,5 % | **échec** |
| 3. Avec les tests 30, 31 et 40 nuits (mesuré) | 8 / 8 | 100 % | succès |

Message du rapport 2 : `Rule violated for class emi.booking.PriceCalculator: branches covered ratio is 0.87, but expected minimum is 0.90`. La branche manquante est le cas « vrai » de `nights > 30`.

**Q5. Pourquoi le build échoue-t-il alors que les tests réussissent ?**
Les tests existants ne cassent pas, mais aucun n'exécute la nouvelle branche. L'objectif `check` de JaCoCo compare 87,5 % au seuil de 90 % et fait échouer la phase `verify`. En CI, c'est une *quality gate* : du code insuffisamment testé ne peut pas passer inaperçu.

**Q6. La démarche respecte-t-elle le TDD ?**
Non. Le code de la règle 5 a été écrit **avant** son test (*test-after*). En TDD, on aurait d'abord écrit le test à 31 nuits, constaté son échec, puis ajouté le `if`.

**Q7. 100 % de couverture garantit-il l'absence d'anomalies ?**
Non. La couverture dit que le code a été **exécuté**, pas que son résultat est **correct**, et elle ne voit pas le code **absent**. Exemples :
- Si les tests utilisent seulement 5, 10 et 31 nuits, écrire `nights > 7` au lieu de `nights >= 7` garde 100 % de branches, mais la remise est fausse à 7 nuits.
- Si la règle 5 avait été oubliée dans le code, la couverture serait restée à 100 %.

---

## Étape 3 – Contrat de l'API

| Opération | Entrée | Authentification | Précondition | Résultat attendu | Postcondition |
|---|---|---|---|---|---|
| GET /ping | – | non | API démarrée | 201 | aucune |
| GET /booking | filtres facultatifs `firstname`, `lastname`, `checkin`, `checkout` | non | – | 200, tableau de `bookingid` | aucune |
| POST /booking | corps complet | non | données valides | 200, `bookingid` + `booking` | réservation créée |
| GET /booking/{id} | `id` | non | réservation existante | 200, données de la réservation | aucune |
| POST /auth | `username`, `password` | – | compte valide | 200, `token` | jeton utilisable |
| PUT /booking/{id} | `id` + corps complet | oui | réservation à nous | 200, nouvelles données | tout est remplacé |
| PATCH /booking/{id} | `id` + champs à modifier | oui | réservation à nous | 200 | seuls ces champs changent |
| DELETE /booking/{id} | `id` | oui | réservation à nous | 201 | GET renvoie 404 |

L'authentification se transmet par le cookie `token=...`. Sans jeton valide, l'API renvoie 403.

**Q8. Contrat ou réponses observées ?**
- Le contrat dit ce que l'API **doit** faire ; une réponse observée dit ce qu'elle **fait**, bugs compris. Copier l'observation reviendrait à valider l'anomalie.
- Non, un statut 200 ne suffit pas : si on envoie 700 et que l'API renvoie 500, la requête a abouti mais la donnée est fausse.
- Assertions à prévoir : statut, type de contenu, présence de l'identifiant, valeurs métier (prix, nom, dates, acompte), puis relecture par GET.
- Vérifier tous les champs partout n'est pas pertinent : les tests deviennent fragiles et répétitifs. On vérifie ce qui concerne l'objectif du test. La vérification complète se justifie pour la création, le PUT (tout est remplacé) et le PATCH (le reste est conservé).

---

## Étape 4 – REST Assured

> **Écart par rapport au sujet.** Le sujet propose `.setAccept(ContentType.JSON)`. REST Assured envoie alors `Accept: application/json, application/javascript, text/javascript, text/json`, et l'API répond **418 I'm a Teapot** sur `/booking/{id}`. `/ping` fonctionne quand même, ce qui cache le problème. `ApiConfig` utilise donc `.setAccept("application/json")`.

**Q9. Origine de `given() / when() / then()`**
Cette syntaxe s'inspire du **BDD** (Gherkin : Given, When, Then).

| REST Assured | Rôle | AAA |
|---|---|---|
| `given()` | préparer la requête : URL, en-têtes, corps, paramètres | Arrange |
| `when()` | envoyer la requête : `get`, `post`, `put`... | Act |
| `then()` | vérifier la réponse | Assert |

**Q10. Comment Maven distingue-t-il les deux types de tests ?**
Par le **nom de la classe**, pas par `@Test`. Surefire (phase `test`) prend `*Test` ; Failsafe (phases `integration-test` et `verify`) prend `*IT`.
Renommée `BookingApiTest`, la classe serait exécutée par Surefire dès `mvn test`. Les tests unitaires dépendraient alors du réseau, et `-DskipITs` ne les désactiverait plus. Failsafe ne trouverait plus aucun test et ferait échouer `mvn verify` à cause de `failIfNoTests=true`.

---

## Étape 5 – Données de test et authentification

Organisation de `BookingApiIT` :

| Élément | Rôle |
|---|---|
| `bookingId`, `bookingFirstname` | ce que le nettoyage doit connaître |
| `newBookingRequest()` | données fictives avec un prénom unique (UUID) |
| `createBooking()` | POST + mémorisation de l'identifiant avant les assertions métier |
| `getBooking()`, `putBooking()`, `deleteBooking()`, `obtainToken()` | requêtes réutilisables |
| `verifyOwnership()` | vérifie que la réservation porte notre prénom avant toute modification |
| `cleanBooking()` → `deleteIfOwned()` | après chaque test : supprime si la réservation existe encore, puis vérifie le 404 |

**Q11. Intérêt de `@AfterEach`**
- La méthode s'exécute **même si le test échoue**. Des instructions placées en fin de test seraient sautées à la première assertion fausse et la réservation resterait dans l'API. Elle évite aussi de répéter le code.
- Équivalent TestNG : `@AfterMethod`, avec `alwaysRun = true` pour l'exécuter aussi si une configuration précédente a échoué.
- L'API est partagée et réinitialisée régulièrement : un identifiant peut désigner la réservation de quelqu'un d'autre. Contrôler le prénom unique évite de supprimer ses données.

**Q12. Pourquoi un GET après le POST ?**
La réponse du POST peut simplement répéter ce qu'on a envoyé. Le GET prouve que les données ont été **enregistrées** et sont relisibles. Il détecte les défauts de persistance : donnée non sauvegardée, champ tronqué ou mal converti, mauvais identifiant.

**Q13. POST + GET dans un même test : SRP respecté ?**
Oui. Le test a une seule raison d'échouer sur le plan fonctionnel : « une réservation créée est consultable avec les bonnes données ». Le GET sert à vérifier l'effet du POST. Le principe serait violé si on ajoutait dans la même méthode une modification et une suppression sans rapport.

**Q14. `pathParam()` / `queryParam()` et `hasItem()`**
- `pathParam("id", 5)` remplit le chemin : `/booking/5`. Il **désigne une ressource**.
- `queryParam("firstname", "Ali")` s'ajoute après `?` : `/booking?firstname=Ali`. Il **filtre** une collection.
- L'API est partagée : la taille de la liste dépend des autres utilisateurs. `hasItem(bookingId)` vérifie seulement ce qui nous intéresse. La matrice demande aussi l'exclusion : une seconde réservation avec un autre prénom est créée, et on vérifie `not(hasItem(otherId))`.

---

## Étape 6 – Matrice des tests

| ID | Méthode | Vérification principale |
|---|---|---|
| API-01 | `shouldReachApi` | 201 |
| API-02 | `shouldCreateAndGetBooking` | POST 200, GET 200, tous les champs |
| API-03 | `shouldFilterBookingsByFirstname` | notre id présent, l'autre absent |
| API-04 | `shouldReplaceBooking` | PUT 200, GET égal aux nouvelles valeurs |
| API-05 | `shouldRejectUpdateWithoutValidToken` (2 cas) | PUT 403, données inchangées |
| API-06 | `shouldDeleteBooking` | DELETE 201, GET 404 |
| API-07 | `shouldPartiallyUpdateBooking` | seul `additionalneeds` change |
| API-08 | `shouldListBookings` | 200, tableau JSON |
| API-09 | `shouldMatchBookingSchema` | conformité au schéma + prix et dates |

Le sujet annonce API-04 à API-09, mais son tableau s'arrête à API-08. J'ai nommé API-09 le scénario de validation du schéma (6.2).

`response.as(BookingRequest.class)` transforme le JSON en record avec Jackson. Deux records sont égaux si **tous** leurs champs sont égaux : un seul `assertEquals` vérifie donc toute la réservation.

**Q15. `matchesJsonSchemaInClasspath()`**
- La méthode charge le schéma depuis le classpath (`src/test/resources`) et vérifie la **structure** de la réponse : champs obligatoires et types.
- Le schéma ne connaît pas les **valeurs** attendues, d'où les assertions métier.
- Exemple conforme mais faux : on réserve à 700 du 10 au 17 mars, et l'API renvoie `totalprice: 500` avec un `checkout` antérieur au `checkin`. Les types sont bons, le contenu est incorrect.

---

## Étape 7 – Fiabilité et campagnes

**7.1 Indépendance.** Chaque scénario a été lancé seul (9 exécutions réussies), puis la campagne complète deux fois : 10/10 à chaque fois. `cleanBooking()` vérifie lui-même le 404 après suppression ; un nettoyage raté ferait donc échouer le test.

**7.2 Échec provoqué.** Dans une copie du projet, le montant attendu d'API-02 a été remplacé par 999 :

```text
JSON path totalprice doesn't match.
Expected: <999>
  Actual: <700>
```

`log().ifValidationFails()` a affiché la réponse complète, dans laquelle le prix vaut bien 700. Diagnostic : la donnée envoyée et la donnée reçue sont identiques, c'est donc la valeur attendue du test qui est fausse (ligne « HTTP 200 avec un montant incorrect » du tableau du sujet).

**7.3 Smoke et régression**

| Campagne | Tests API | Durée des tests API | Couverture fonctionnelle |
|---|---|---|---|
| Smoke (`-Psmoke`) | 2 | 4,4 s | disponibilité et lecture de la liste |
| Régression | 10 | 34,9 s | création, lecture, filtre, modification, sécurité, suppression, contrat |

Dans IntelliJ : *Run > Edit Configurations > + > JUnit*, choisir **Tags** au lieu de *Class*, saisir `smoke`, puis lancer.

**Q16. `@Tag`**
- `@Tag` attribue une étiquette à un test pour le sélectionner à l'exécution. Équivalent TestNG : `@Test(groups = "smoke")`.
- Critères pour le smoke : fonction critique, test rapide, stable, avec peu de données à préparer. Il répond à « l'application est-elle assez saine pour continuer ? ». Les cas d'erreur, les variantes et les contrôles détaillés vont dans la régression.

---

## Étape 8 – Intégration continue

Le fichier `.github/workflows/ci.yml` contient deux jobs :
1. `unit-tests` : tests unitaires et seuil JaCoCo, à chaque push et pull request ;
2. `api-tests` : lancé seulement si le premier réussit (`needs: unit-tests`).

`permissions: contents: read` applique le moindre privilège, et `if: always()` publie les rapports même après un échec.

**Résultats observés sur GitHub Actions**

| Exécution | `unit-tests` | `api-tests` | Artefacts publiés |
|---|---|---|---|
| [Premier push sur `main`](https://github.com/Bl-lh/tp5-tests/actions/runs/51684554451) | succès | succès | `unit-reports`, `api-reports` |
| [`demo-echec` : assertion fausse](https://github.com/Bl-lh/tp5-tests/actions/runs/51684896967) | **échec** | **ignoré** (*skipped*) | `unit-reports` seulement |
| [`demo-echec` : test supprimé](https://github.com/Bl-lh/tp5-tests/actions/runs/51684905274) | succès | succès | `unit-reports`, `api-reports` |

Le test de démonstration (`DemoEchecTest`) attendait 999 au lieu de 630. Son échec a bloqué le second job grâce à `needs`, mais les rapports unitaires sont restés téléchargeables grâce à `if: always()`.

Lors de cet échec, `unit-reports` est bien plus petit (8,7 Ko au lieu de 70,5 Ko). La même erreur reproduite en local l'explique : le build s'arrête à la phase `test`. `target/surefire-reports` existe, mais **pas** `target/site/jacoco`, car le rapport JaCoCo est généré plus tard, à la phase `verify`.

**Q17. Assertion incorrecte ou seuil JaCoCo non respecté ?**

| | Assertion incorrecte | Seuil non respecté |
|---|---|---|
| Phase | `test` (Surefire) | `verify` (JaCoCo `check`) |
| Signification | le comportement ne correspond pas à l'attendu | les tests passent, mais une partie du code n'est pas testée |
| Rapport JaCoCo | absent | présent |
| Correction | corriger le code ou le test | ajouter des tests |

Publier les rapports même en cas d'échec est important, car c'est justement à ce moment qu'on en a besoin. Le runner est détruit à la fin du job : sans artefact, le détail des échecs serait perdu.

---

## Bonus

Les approfondissements facultatifs (Newman, Docker, exécution parallèle, Jenkins) ne sont pas réalisés.
