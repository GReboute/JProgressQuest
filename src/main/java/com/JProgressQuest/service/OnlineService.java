package com.JProgressQuest.service;

import com.JProgressQuest.model.Constants;
import com.JProgressQuest.model.Game;
import com.JProgressQuest.model.Game.OnlineInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Service gérant le mode en ligne de Progress Quest (multijoueur).
 * Assure la communication avec les serveurs de royaumes (ex: Alpaquil).
 * Gère la création de personnage en ligne, l'envoi de rapports de progression (Brag),
 * la gestion de guilde (Guildify) et de devise (Motto),
 * ainsi que le calcul de la signature de validation LFSR.
 */
public class OnlineService {

    private static final Logger logger = LoggerFactory.getLogger(OnlineService.class);

    private final HttpClient httpClient;

    public record CreateResult(boolean success, OnlineInfo onlineInfo, String errorMessage) {}
    public record BragResult(boolean success, String reportMessage, String rawResponse, String errorMessage) {}
    public record GuildResult(boolean success, String message, String url, String errorMessage) {}

    /**
     * Constructeur par défaut avec un HttpClient standard.
     */
    public OnlineService() {
        this(HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(10))
                .build());
    }

    /**
     * Constructeur avec injection d'HttpClient (utile pour les tests unitaires / mocks).
     */
    public OnlineService(HttpClient httpClient) {
        this.httpClient = Objects.requireNonNull(httpClient, "HttpClient ne peut pas être null");
    }

    /**
     * Algorithme Linear Feedback Shift Register (LFSR) utilisé par Progress Quest
     * pour signer les requêtes vers le serveur avec la clé secrète du personnage.
     * Reproduit fidèlement la fonction LFSR de l'implémentation originale (Delphi / JavaScript).
     *
     * @param pt   Le texte à signer (à partir de "cmd=" jusqu'avant "&p=")
     * @param salt Le passkey du personnage
     * @return Valeur entière 32-bit signée issue du LFSR
     */
    public static int lfsr(String pt, int salt) {
        int result = salt;
        if (pt != null) {
            for (int k = 0; k < pt.length(); ++k) {
                int bit = 1 & ((result >> 31) ^ (result >> 5));
                result = (result << 1) ^ bit ^ (int) pt.charAt(k);
            }
        }
        for (int kk = 0; kk < 10; ++kk) {
            int bit = 1 & ((result >> 31) ^ (result >> 5));
            result = (result << 1) ^ bit;
        }
        return result;
    }

    /**
     * Calcule le validateur pour une URL donnée et le passkey du personnage.
     */
    public static String computeValidator(String url, int passkey) {
        if (url == null) return "0";
        int cmdIdx = url.indexOf("cmd=");
        if (cmdIdx == -1) return "0";
        String sub = url.substring(cmdIdx);
        return Integer.toString(lfsr(sub, passkey));
    }

    /**
     * Encodage URL standard conforme à l'application web d'origine (espaces convertis en '+').
     */
    public static String urlEncode(String value) {
        if (value == null) return "";
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /**
     * Crée un personnage sur le serveur Progress Quest.
     *
     * @param name  Le nom du héros
     * @param realm Le royaume (ex: "Alpaquil")
     * @return CompletableFuture avec le résultat de la création
     */
    public CompletableFuture<CreateResult> createCharacter(String name, String realm) {
        return createCharacter(name, realm, Constants.DEFAULT_HOST);
    }

    /**
     * Crée un personnage sur un serveur spécifique.
     */
    public CompletableFuture<CreateResult> createCharacter(String name, String realm, String host) {
        if (host == null || host.trim().isEmpty()) {
            host = Constants.DEFAULT_HOST;
        }
        if (!host.endsWith("?")) {
            host += "?";
        }
        final String targetHost = host;

        String url = targetHost + "cmd=create&name=" + urlEncode(name) +
                "&realm=" + urlEncode(realm) + Constants.REV_STRING;
        logger.info("Création de personnage en ligne vers: {}", url);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", "JProgressQuest/1.0")
                .GET()
                .build();

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(response -> {
                    String body = response.body() != null ? response.body().trim() : "";
                    logger.info("Réponse du serveur Progress Quest (HTTP {}): {}", response.statusCode(), body);

                    String[] parts = body.split("\\|", 2);
                    if (parts.length >= 2 && parts[0].equalsIgnoreCase("ok")) {
                        try {
                            int passkey = Integer.parseInt(parts[1].trim());
                            OnlineInfo onlineInfo = new OnlineInfo(realm, targetHost, passkey);
                            return new CreateResult(true, onlineInfo, null);
                        } catch (NumberFormatException e) {
                            return new CreateResult(false, null, "Clé de passe invalide renvoyée par le serveur : " + parts[1]);
                        }
                    } else {
                        return new CreateResult(false, null, body.isEmpty() ? "Erreur de création inconnue" : body);
                    }
                })
                .exceptionally(ex -> {
                    logger.error("Erreur réseau lors de la création du personnage", ex);
                    return new CreateResult(false, null, "Impossible de joindre le serveur Progress Quest : " + ex.getMessage());
                });
    }

    /**
     * Construit l'URL complète de rapport (Brag) sans le validateur ni la devise.
     */
    public String buildBragUrlBase(Game game, String trigger) {
        String host = (game.getOnlineInfo() != null && game.getOnlineInfo().getHost() != null)
                ? game.getOnlineInfo().getHost()
                : Constants.DEFAULT_HOST;
        if (!host.endsWith("?")) {
            host += "?";
        }

        StringBuilder sb = new StringBuilder(host);
        sb.append("cmd=b&t=").append(trigger);

        // Traits
        sb.append("&n=").append(urlEncode(String.valueOf(game.getTrait("Name"))));
        sb.append("&r=").append(urlEncode(String.valueOf(game.getTrait("Race"))));
        sb.append("&c=").append(urlEncode(String.valueOf(game.getTrait("Class"))));
        sb.append("&l=").append(urlEncode(String.valueOf(game.getTrait("Level"))));

        // Stats et progression
        int expPos = game.getExpBar() != null ? game.getExpBar().getPosition() : 0;
        sb.append("&x=").append(expPos);
        sb.append("&i=").append(urlEncode(game.getBestEquipment() != null ? game.getBestEquipment() : ""));
        sb.append("&z=").append(urlEncode(game.getBestSpell() != null ? game.getBestSpell() : ""));
        sb.append("&k=").append(urlEncode(game.getBestStat() != null ? game.getBestStat() : ""));
        sb.append("&a=").append(urlEncode(game.getBestPlot() != null && !game.getBestPlot().isEmpty() ? game.getBestPlot() : "Prologue"));

        String realm = (game.getOnlineInfo() != null && game.getOnlineInfo().getRealm() != null)
                ? game.getOnlineInfo().getRealm()
                : Constants.DEFAULT_REALM;
        sb.append("&h=").append(urlEncode(realm));
        sb.append(Constants.REV_STRING);

        return sb.toString();
    }

    /**
     * Envoie un rapport d'avancement au serveur Progress Quest (Brag).
     * Triggers supportés :
     * 's' : Démarrage de partie
     * 'l' : Montée de niveau
     * 'a' : Acte d'intrigue complété
     * 'b' : Vantardise manuelle (touche B)
     * 'm' : Mise à jour de devise (touche M)
     *
     * @param game     L'état du jeu actuel
     * @param trigger  Code du déclencheur
     * @param andSeeIt Si true, ouvre la fiche du héros dans le navigateur
     * @return CompletableFuture avec le résultat du rapport
     */
    public CompletableFuture<BragResult> brag(Game game, String trigger, boolean andSeeIt) {
        if (game == null || !game.isOnline()) {
            return CompletableFuture.completedFuture(new BragResult(false, null, null, "Le personnage n'est pas en ligne"));
        }

        String urlBase = buildBragUrlBase(game, trigger);
        int passkey = game.getOnlineInfo().getPasskey();
        String validator = computeValidator(urlBase, passkey);

        String fullUrl = urlBase + "&p=" + validator + "&m=" + urlEncode(game.getMotto() != null ? game.getMotto() : "");
        logger.info("Envoi rapport en ligne (trigger='{}'): {}", trigger, fullUrl);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(fullUrl))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", "JProgressQuest/1.0")
                .GET()
                .build();

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(response -> {
                    String body = response.body() != null ? response.body().trim() : "";
                    logger.debug("Réponse Brag (HTTP {}): {}", response.statusCode(), body);

                    String reportMessage = null;
                    if (body.toLowerCase().startsWith("report|")) {
                        reportMessage = body.substring(7);
                    }

                    if (andSeeIt) {
                        openCharacterPage(game);
                    }

                    return new BragResult(true, reportMessage, body, null);
                })
                .exceptionally(ex -> {
                    logger.error("Erreur lors de l'envoi du rapport en ligne", ex);
                    return new BragResult(false, null, null, ex.getMessage());
                });
    }

    /**
     * Rejoint ou change de guilde sur le serveur Progress Quest.
     *
     * @param game  L'état du jeu
     * @param guild Nom de la guilde choisie
     * @return CompletableFuture avec le message du serveur et l'URL de guilde éventuelle
     */
    public CompletableFuture<GuildResult> guildify(Game game, String guild) {
        if (game == null || !game.isOnline() || guild == null) {
            return CompletableFuture.completedFuture(new GuildResult(false, null, null, "Personnage hors ligne ou guilde invalide"));
        }

        game.setGuild(guild);

        String host = (game.getOnlineInfo() != null && game.getOnlineInfo().getHost() != null)
                ? game.getOnlineInfo().getHost()
                : Constants.DEFAULT_HOST;
        if (!host.endsWith("?")) {
            host += "?";
        }

        StringBuilder sb = new StringBuilder(host);
        sb.append("cmd=guild");
        sb.append("&n=").append(urlEncode(String.valueOf(game.getTrait("Name"))));
        sb.append("&r=").append(urlEncode(String.valueOf(game.getTrait("Race"))));
        sb.append("&c=").append(urlEncode(String.valueOf(game.getTrait("Class"))));
        sb.append("&l=").append(urlEncode(String.valueOf(game.getTrait("Level"))));

        String realm = (game.getOnlineInfo() != null && game.getOnlineInfo().getRealm() != null)
                ? game.getOnlineInfo().getRealm()
                : Constants.DEFAULT_REALM;
        sb.append("&h=").append(urlEncode(realm));
        sb.append(Constants.REV_STRING);
        sb.append("&guild=").append(urlEncode(guild));

        String urlWithoutValidator = sb.toString();
        String validator = computeValidator(urlWithoutValidator, game.getOnlineInfo().getPasskey());
        String fullUrl = urlWithoutValidator + "&p=" + validator;

        logger.info("Envoi requête guilde: {}", fullUrl);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(fullUrl))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", "JProgressQuest/1.0")
                .GET()
                .build();

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(response -> {
                    String body = response.body() != null ? response.body().trim() : "";
                    logger.info("Réponse requête guilde (HTTP {}): {}", response.statusCode(), body);

                    String[] parts = body.split("\\|", 2);
                    String message = parts.length > 0 ? parts[0] : "";
                    String navUrl = parts.length > 1 ? parts[1].trim() : null;

                    if (navUrl != null && !navUrl.isEmpty()) {
                        openBrowser(navUrl);
                    }

                    return new GuildResult(true, message, navUrl, null);
                })
                .exceptionally(ex -> {
                    logger.error("Erreur lors de la requête de guilde", ex);
                    return new GuildResult(false, null, null, ex.getMessage());
                });
    }

    /**
     * Ouvre la page du personnage dans le Hall of Fame sur le site Progress Quest.
     */
    public void openCharacterPage(Game game) {
        if (game == null || !game.isOnline()) return;
        String name = String.valueOf(game.getTrait("Name"));
        String host = game.getOnlineInfo() != null ? game.getOnlineInfo().getHost() : Constants.DEFAULT_HOST;
        openCharacterPage(name, host);
    }

    public void openCharacterPage(String characterName) {
        openCharacterPage(characterName, Constants.DEFAULT_HOST);
    }

    public void openCharacterPage(String characterName, String realm, String host) {
        openCharacterPage(characterName, host);
    }

    /**
     * Ouvre la page web du personnage par nom et hôte.
     */
    public void openCharacterPage(String characterName, String host) {
        if (host == null || host.isEmpty()) host = Constants.DEFAULT_HOST;
        if (!host.endsWith("?")) host += "?";
        String url = host + "name=" + urlEncode(characterName);
        openBrowser(url);
    }

    /**
     * Ouvre une URL dans le navigateur par défaut de l'utilisateur,
     * avec gestion multi-plateformes (Desktop API, xdg-open sous Linux, open sous macOS, cmd sous Windows).
     */
    public static void openBrowser(String url) {
        if (url == null || url.trim().isEmpty()) return;
        logger.info("Ouverture du navigateur web: {}", url);
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
                return;
            }
        } catch (Throwable t) {
            logger.warn("Desktop.browse() indisponible ({}), tentative d'exécution directe...", t.getMessage());
        }

        String os = System.getProperty("os.name", "").toLowerCase();
        try {
            if (os.contains("win")) {
                new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
            } else if (os.contains("mac")) {
                new ProcessBuilder("open", url).start();
            } else {
                new ProcessBuilder("xdg-open", url).start();
            }
        } catch (IOException e) {
            logger.error("Impossible d'ouvrir le navigateur pour l'URL: {}", url, e);
        }
    }
}
