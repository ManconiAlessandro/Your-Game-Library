package com.your_game_library;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Turns IGDB answers into library games. */
final class IgdbMapper {

    /** Everything toGame() reads. */
    static final String DETAIL_FIELDS = "fields name, summary, storyline, url, category, game_type, first_release_date, " +
            "total_rating, aggregated_rating, cover.url, genres.name, themes.name, " +
            "keywords.name, platforms.name, similar_games.name, similar_games.id, " +
            "websites.url, websites.category, external_games.url, external_games.category, " +
            "language_supports.language.name, screenshots.url, slug; ";

    private IgdbMapper() {
    }

    /** The result has no status yet: its category is empty. */
    static Game toGame(IgdbGame igdb) {
        List<String> genres = new ArrayList<>();
        if (igdb.genres != null) for (IgdbGame.Genre g : igdb.genres) genres.add(g.name);

        List<String> tags = new ArrayList<>();
        if (igdb.themes != null) for (IgdbGame.Theme t : igdb.themes) tags.add(t.name);
        if (igdb.keywords != null) for (IgdbGame.Keyword k : igdb.keywords) tags.add(k.name);

        List<String> screenshots = new ArrayList<>();
        if (igdb.screenshots != null) {
            for (IgdbGame.Screenshot s : igdb.screenshots) screenshots.add(getHighResUrl(s.url, "t_720p"));
        }

        List<String> platforms = new ArrayList<>();
        if (igdb.platforms != null) for (IgdbGame.Platform p : igdb.platforms) platforms.add(p.name);

        List<String> similar = new ArrayList<>();
        if (igdb.similar_games != null) {
            for (IgdbGame.SimilarGame sg : igdb.similar_games) similar.add(sg.name + "|" + sg.id);
        }

        List<String> languages = new ArrayList<>();
        if (igdb.language_supports != null) {
            for (IgdbGame.LanguageSupport ls : igdb.language_supports) {
                if (ls.language != null && !languages.contains(ls.language.name)) languages.add(ls.language.name);
            }
        }

        String steam = "";
        String ps = "";
        String xbox = "";
        String nintendo = "";
        if (igdb.websites != null) {
            for (IgdbGame.Website w : igdb.websites) {
                String url = (w.url != null) ? w.url.toLowerCase() : "";
                if (w.category == 13 || url.contains("steampowered.com") || url.contains("steamcommunity.com")) {
                    if (steam.isEmpty()) steam = w.url;
                } else if (url.contains("playstation.com")) {
                    if (ps.isEmpty()) ps = w.url;
                } else if (url.contains("xbox.com") || url.contains("microsoft.com")) {
                    if (url.contains("/p/") || url.contains("/games/") || url.contains("store")) {
                        if (xbox.isEmpty()) xbox = w.url;
                    }
                } else if (url.contains("nintendo.com") || url.contains("nintendo.co")) {
                    if (nintendo.isEmpty()) nintendo = w.url;
                }
            }
        }

        String cover = igdb.cover != null ? getHighResUrl(igdb.cover.url, "t_1080p") : null;
        float rating = (float) (igdb.total_rating / 10.0f);

        Game game = new Game(
                igdb.id, igdb.name, "", igdb.summary, rating, cover, tags, genres, screenshots,
                formatReleaseDate(igdb.first_release_date), "", steam, languages, similar, "", platforms,
                rating, igdb.storyline != null ? igdb.storyline : "", igdb.url,
                getCategoryName(igdb.category, igdb.name), xbox, ps, nintendo, new ArrayList<>(), cover,
                null, null, null, null, null, null, null, null, null, null, null
        );
        game.setRawgSlug(igdb.slug);
        return game;
    }

    /** "main|extras|100%", with "-" for an unknown time. */
    static String toHltb(IgdbTimeToBeat times) {
        return hours(times.hastily) + "|" + hours(times.normally) + "|" + hours(times.completely);
    }

    private static String hours(int seconds) {
        return seconds / 3600 > 0 ? (seconds / 3600) + "h" : "-";
    }

    private static String formatReleaseDate(long seconds) {
        if (seconds <= 0) return "TBA";
        return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date(seconds * 1000L));
    }

    static String getCategoryName(Integer catId, String gameName) {
        if (catId == null) return "";

        if (catId == 0 && gameName != null) {
            String name = gameName.toLowerCase();
            if (name.contains("bundle") || name.contains("collection")) return "Bundle";
            if (name.contains("edition") || name.contains("version")) return "Special Edition";
            if (name.contains("expansion") || name.contains("dlc")) return "Expansion";
            return "";
        }

        switch (catId) {
            case 1: return "DLC / Addon";
            case 2: return "Expansion";
            case 3: return "Bundle";
            case 4: return "Standalone Expansion";
            case 5: return "Mod";
            case 6: return "Episode";
            case 7: return "Season Pass";
            case 8: return "Remake";
            case 9: return "Remaster";
            case 10: return "Expanded Game";
            case 11: return "Port";
            case 13: return "Pack";
            default: return "";
        }
    }

    private static String getHighResUrl(String url, String sizeTag) {
        if (url == null || url.isEmpty()) return null;
        if (url.startsWith("//")) url = "https:" + url;
        return url.replaceAll("t_\\w+", sizeTag);
    }
}
