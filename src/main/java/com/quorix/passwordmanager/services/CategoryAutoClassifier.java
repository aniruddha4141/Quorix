package com.quorix.passwordmanager.services;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Local, offline rule-based classifier that maps websites, Android package names, and site titles
 * to Quorix's built-in categories (Work, Banking, Email, Social Media, Shopping, Entertainment, Other).
 */
public final class CategoryAutoClassifier {

    private static final Map<String, List<String>> PRIORITY_DOMAIN_RULES = new LinkedHashMap<>();
    private static final Map<String, List<String>> CATEGORY_RULES = new LinkedHashMap<>();

    static {
        // Specific multi-segment/subdomain rules evaluated before generic brand keywords.
        PRIORITY_DOMAIN_RULES.put("Work", List.of("aws.amazon", "console.aws", "cloud.google", "console.cloud"));
        PRIORITY_DOMAIN_RULES.put("Entertainment", List.of("music.apple", "music.youtube", "xbox.live.com"));
        PRIORITY_DOMAIN_RULES.put("Email", List.of("mail.google", "zoho.com/mail", "icloud.com/mail"));
        PRIORITY_DOMAIN_RULES.put("Shopping", List.of("apple.com/shop"));

        // Order matters: more specific categories (Banking, Email) are checked before broad Work/Shopping/Social.
        CATEGORY_RULES.put("Banking", List.of(
                "paypal", "stripe", "wise.com", "revolut", "venmo", "cash.app",
                "paytm", "phonepe", "razorpay", "gpay", "bharatpe", "cred.club",
                "hdfc", "icici", "sbi", "onlinesbi", "axisbank", "kotak", "yesbank", "indusind",
                "chase", "bankofamerica", "wellsfargo", "citibank", "citi.com", "hsbc", "barclays",
                "capitalone", "amex", "americanexpress", "discover", "visa", "mastercard",
                "zerodha", "kite.zerodha", "groww", "upstox", "angelone", "coinbase", "binance",
                "kraken", "metamask", "robinhood", "fidelity", "vanguard", "schwab", "etrade",
                "intuit", "turbotax", "quickbooks", "mint", "netbanking", "bank", "finance",
                "brokerage", "trading", "wallet", "upi", "incometax", "epfindia"
        ));

        CATEGORY_RULES.put("Email", List.of(
                "mail.google", "gmail", "outlook", "hotmail", "live.com", "yahoo", "ymail",
                "proton", "protonmail", "tuta", "tutanota", "zoho.com/mail", "zohomail",
                "icloud.com/mail", "fastmail", "gmx", "rediffmail", "webmail", "roundcube", "mail."
        ));

        CATEGORY_RULES.put("Social Media", List.of(
                "facebook", "fb.com", "katana", "instagram", "twitter", "x.com", "linkedin",
                "reddit", "discord", "snapchat", "tiktok", "pinterest", "tumblr", "threads.net",
                "mastodon", "bsky", "bluesky", "whatsapp", "telegram", "signal", "wechat",
                "skype", "quora", "medium", "substack", "meetup", "tinder", "bumble", "hinge"
        ));

        CATEGORY_RULES.put("Entertainment", List.of(
                "netflix", "youtube", "youtu.be", "twitch", "spotify", "soundcloud",
                "music.apple", "music.youtube", "jiosaavn", "gaana", "wynk", "primevideo",
                "hotstar", "disneyplus", "hulu", "max.com", "hbomax", "peacocktv", "paramountplus",
                "crunchyroll", "funimation", "imdb", "letterboxd", "goodreads", "steam",
                "steampowered", "epicgames", "playstation", "xbox", "nintendo", "roblox",
                "minecraft", "ea.com", "ubisoft", "riotgames", "leagueoflegends", "valorant",
                "blizzard", "battle.net", "chess.com", "lichess", "espn", "cricbuzz", "dream11"
        ));

        CATEGORY_RULES.put("Shopping", List.of(
                "amazon", "amzn", "flipkart", "myntra", "ajio", "meesho", "nykaa", "ebay",
                "walmart", "target", "bestbuy", "etsy", "aliexpress", "alibaba", "temu",
                "shein", "shopify", "ikea", "store.", "shop.", "zomato", "swiggy",
                "ubereats", "doordash", "grubhub", "instacart", "blinkit", "zepto", "bigbasket",
                "uber", "ola", "lyft", "airbnb", "booking.com", "makemytrip", "goibibo",
                "irctc", "expedia", "agoda", "skyscanner", "dominos", "pizzahut", "starbucks",
                "mcdonalds", "nike", "adidas", "puma", "zara", "hm.com", "apple.com/shop"
        ));

        CATEGORY_RULES.put("Work", List.of(
                "github", "gitlab", "bitbucket", "stackoverflow", "npmjs", "pypi", "mvnrepository",
                "docker", "kubernetes", "aws.amazon", "console.aws", "azure", "cloud.google",
                "console.cloud", "digitalocean", "vercel", "netlify", "heroku", "render.com",
                "railway.app", "supabase", "firebase", "cloudflare", "atlassian", "jira",
                "confluence", "trello", "asana", "notion", "linear.app", "slack", "zoom",
                "teams.microsoft", "microsoftonline", "office", "figma", "canva", "miro",
                "adobe", "jetbrains", "visualstudio", "vscode", "openai", "chatgpt",
                "anthropic", "claude.ai", "gemini", "huggingface", "kaggle", "colab",
                "boot.dev", "udemy", "coursera", "edx", "leetcode", "hackerrank",
                "codeforces", "codecademy", "freecodecamp", "geeksforgeeks", "replit",
                "codepen", "postman", "oracle", "salesforce", "hubspot", "zendesk",
                "dev.", "docs.", "localhost", "127.0.0.1", "192.168."
        ));
    }

    private CategoryAutoClassifier() {
    }

    /**
     * Classifies a credential into one of the default category names based on its website URL and name.
     */
    public static String classify(String websiteName, String websiteUrl) {
        String haystack = buildHaystack(websiteName, websiteUrl);
        if (haystack.isBlank()) {
            return "Other";
        }
        String specificMatch = matchRuleSet(haystack, PRIORITY_DOMAIN_RULES);
        if (specificMatch != null) {
            return specificMatch;
        }
        String generalMatch = matchRuleSet(haystack, CATEGORY_RULES);
        return generalMatch != null ? generalMatch : "Other";
    }

    private static String matchRuleSet(String haystack, Map<String, List<String>> rules) {
        for (Map.Entry<String, List<String>> entry : rules.entrySet()) {
            for (String keyword : entry.getValue()) {
                if (matchesKeyword(haystack, keyword)) {
                    return entry.getKey();
                }
            }
        }
        return null;
    }

    private static boolean matchesKeyword(String haystack, String keyword) {
        int idx = haystack.indexOf(keyword);
        while (idx >= 0) {
            boolean leftBoundary = idx == 0 || isBoundaryChar(haystack.charAt(idx - 1));
            int end = idx + keyword.length();
            boolean rightBoundary = end == haystack.length() || isBoundaryChar(haystack.charAt(end));
            if (leftBoundary && (rightBoundary || keyword.endsWith("."))) {
                return true;
            }
            idx = haystack.indexOf(keyword, idx + 1);
        }
        return false;
    }

    private static boolean isBoundaryChar(char ch) {
        return !Character.isLetterOrDigit(ch);
    }

    private static String buildHaystack(String websiteName, String websiteUrl) {
        StringBuilder sb = new StringBuilder();
        if (websiteUrl != null) {
            sb.append(websiteUrl.trim().toLowerCase(Locale.ROOT)).append(' ');
        }
        if (websiteName != null) {
            sb.append(websiteName.trim().toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }
}
