package com.nammakovai.place;

/**
 * How sure we are about a listing. Must match ck_places_verification_status.
 *
 * <ul>
 * <li>NEEDS_VERIFICATION: a known name or research lead; address, branch or opening status not confirmed</li>
 * <li>PLATFORM_CONFIRMED: seen as an active listing on a booking, delivery, cinema or event platform
 * on a known date</li>
 * <li>VERIFIED: checked against the official website, organiser or contact, including the map pin</li>
 * </ul>
 */
public enum VerificationStatus {
    NEEDS_VERIFICATION, PLATFORM_CONFIRMED, VERIFIED
}
