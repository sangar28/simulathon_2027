package com.simulathon.service;

import com.simulathon.exception.InvalidRegistrationException;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Centralized eligibility validator enforcing intercollege participation rules.
 * Excludes Sri Eshwar College of Engineering (SECE) and known equivalent spellings.
 */
@Component
public class CollegeEligibilityValidator {

    private static final List<Pattern> EXCLUDED_COLLEGE_PATTERNS = List.of(
        Pattern.compile("\\bsri\\s+eshwar\\b"),
        Pattern.compile("\\bsri\\s+eswar\\b"),
        Pattern.compile("\\bshri\\s+eshwar\\b"),
        Pattern.compile("\\bshri\\s+eswar\\b"),
        Pattern.compile("\\bsree\\s+eshwar\\b"),
        Pattern.compile("\\bsreeshwar\\b"),
        Pattern.compile("\\bsrieshwar\\b"),
        Pattern.compile("\\bsece\\b")
    );

    private static final String EXCLUDED_EMAIL_DOMAIN = "sece.ac.in";

    public void validateCollegeEligibility(String collegeName, List<String> normalizedEmails) {
        String normalizedCollege = normalizeCollegeName(collegeName);

        for (Pattern pattern : EXCLUDED_COLLEGE_PATTERNS) {
            if (pattern.matcher(normalizedCollege).find()) {
                throw new InvalidRegistrationException(
                    "Participants from Sri Eshwar College of Engineering (SECE) are not eligible for this intercollege registration"
                );
            }
        }

        if (normalizedEmails != null) {
            for (String email : normalizedEmails) {
                if (isExcludedEmailDomain(email)) {
                    throw new InvalidRegistrationException(
                        "Participants using Sri Eshwar College of Engineering (SECE) email domains are not eligible for this intercollege registration"
                    );
                }
            }
        }
    }

    String normalizeCollegeName(String rawCollegeName) {
        if (rawCollegeName == null) {
            return "";
        }
        // Remove periods so acronyms like "S.E.C.E." normalize to "sece", then normalize punctuation/whitespace.
        String withoutDots = rawCollegeName.trim().toLowerCase(Locale.ROOT).replace(".", "");
        String cleaned = withoutDots.replaceAll("[,;/()\\-]+", " ");
        return cleaned.replaceAll("\\s+", " ").trim();
    }

    private boolean isExcludedEmailDomain(String normalizedEmail) {
        if (normalizedEmail == null) {
            return false;
        }
        int atIdx = normalizedEmail.lastIndexOf('@');
        if (atIdx < 0 || atIdx == normalizedEmail.length() - 1) {
            return false;
        }
        String domain = normalizedEmail.substring(atIdx + 1).toLowerCase(Locale.ROOT);
        return domain.equals(EXCLUDED_EMAIL_DOMAIN) || domain.endsWith("." + EXCLUDED_EMAIL_DOMAIN);
    }
}
