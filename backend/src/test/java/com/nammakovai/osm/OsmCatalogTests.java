package com.nammakovai.osm;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.nammakovai.osm.OsmCatalog.Match;
import com.nammakovai.place.VegType;

/** Which category an OpenStreetMap entry ends up in. No database needed. */
class OsmCatalogTests {

    @Test
    void restaurantsKeepTheirCuisinesAndOnlyTheMapCanMakeThemPureVeg() {
        Match biryani = only(Map.of("amenity", "restaurant", "name", "Kovai Biryani Point",
                "cuisine", "biryani;Chinese;regional;indian", "diet:vegetarian", "yes"));
        assertThat(biryani.category()).isEqualTo("restaurant");
        assertThat(biryani.cuisines()).containsExactlyInAnyOrder("biryani", "chinese", "south-indian");
        assertThat(biryani.vegType()).as("serves veg dishes, but not only veg").isNull();

        assertThat(only(Map.of("amenity", "restaurant", "name", "Gowri Shankar", "diet:vegetarian", "only"))
                .vegType()).isEqualTo(VegType.PURE_VEG);
        assertThat(only(Map.of("amenity", "restaurant", "name", "Sree Mess")).category()).isEqualTo("mess");
    }

    @Test
    void aHotelThatOnlyServesFoodIsARestaurant() {
        Match biriyani = only(Map.of("tourism", "hotel", "name", "Aasife Biriyani"));
        assertThat(biriyani.category()).isEqualTo("restaurant");
        assertThat(biriyani.cuisines()).containsExactly("biryani");
        assertThat(only(Map.of("tourism", "hotel", "name", "Punjabi dhaba")).category()).isEqualTo("restaurant");
        assertThat(only(Map.of("tourism", "hotel", "name", "Kongu Mess")).category()).isEqualTo("mess");

        // Rooms or stars: people can sleep there, whatever else the name says.
        assertThat(only(Map.of("tourism", "hotel", "name", "Sibi Lodge & Restaurant")).category())
                .isEqualTo("budget-stays");
        assertThat(only(Map.of("tourism", "hotel", "name", "Grand Veg Hotel", "stars", "3")).category())
                .isEqualTo("mid-range-hotels");
        assertThat(only(Map.of("tourism", "hotel", "name", "Hotel City Tower")).category())
                .isEqualTo("budget-stays");
    }

    @Test
    void chainsAreFastFoodChainsAndTeaShopsAreTeaShops() {
        assertThat(only(Map.of("amenity", "fast_food", "name", "KFC", "brand", "KFC")).category())
                .isEqualTo("quick-service");
        assertThat(only(Map.of("amenity", "fast_food", "name", "Ganesh Fast Food")).category())
                .isEqualTo("local-food-spot");
        assertThat(only(Map.of("amenity", "cafe", "name", "Kovai Tea Stall")).category()).isEqualTo("tea-juice");
        assertThat(only(Map.of("amenity", "cafe", "name", "Brew Room")).category()).isEqualTo("cafe");
    }

    @Test
    void collegesAreSortedByWhatTheirNameSays() {
        assertThat(college("PSG College of Technology")).isEqualTo("engineering-colleges");
        assertThat(college("PSG College of Arts and Science")).isEqualTo("arts-science-colleges");
        assertThat(college("Government Law College")).isEqualTo("law-colleges");
        assertThat(college("Sri Ramakrishna College of Nursing")).isEqualTo("medical-colleges");
        assertThat(college("Nachimuthu Polytechnic College")).isEqualTo("polytechnics");
        assertThat(college("Forest College and Research Institute")).isEqualTo("agri-vet");
        // Whole words only: "Lawrence" is not "law", and an academy is not clearly a college.
        assertThat(OsmCatalog.classify(Map.of("amenity", "college", "name", "Lawrence Academy"))).isEmpty();
    }

    @Test
    void hospitalsGoToTheirSpecialityAndTheRestStayHospitals() {
        assertThat(only(Map.of("amenity", "hospital", "name", "Aravind Eye Hospital")).category())
                .isEqualTo("eye-care");
        assertThat(only(Map.of("amenity", "hospital", "name", "Government Hospital")).category())
                .isEqualTo("government-hospitals");
        assertThat(only(Map.of("amenity", "hospital", "name", "Central Hospital")).category())
                .as("'ent' inside 'Central' is not an ENT hospital").isEqualTo("hospitals");
        assertThat(only(Map.of("amenity", "clinic", "name", "Kovai Clinic")).category()).isEqualTo("clinics");
    }

    @Test
    void unclearPlacesAreLeftOut() {
        assertThat(OsmCatalog.classify(Map.of("tourism", "attraction", "name", "View point"))).isEmpty();
        assertThat(OsmCatalog.classify(Map.of("natural", "water", "name", "Big Tank"))).isEmpty();
        assertThat(OsmCatalog.classify(Map.of("amenity", "place_of_worship", "name", "Shrine"))).isEmpty();
        assertThat(OsmCatalog.classify(Map.of("tourism", "hostel", "name", "PSG Tech Hostel Block A"))).isEmpty();
        assertThat(OsmCatalog.classify(Map.of("leisure", "pitch", "name", "College Ground"))).isEmpty();
        assertThat(OsmCatalog.classify(Map.of("name", "Something"))).isEmpty();
    }

    @Test
    void otherKindsOfPlace() {
        assertThat(only(Map.of("amenity", "place_of_worship", "religion", "hindu", "name", "Koniamman Temple"))
                .category()).isEqualTo("temples");
        assertThat(only(Map.of("amenity", "place_of_worship", "religion", "christian", "name", "CSI Church"))
                .label()).isEqualTo("Church");
        assertThat(only(Map.of("tourism", "hostel", "name", "Sri Ladies Hostel")).category()).isEqualTo("hostels");
        assertThat(only(Map.of("tourism", "hotel", "name", "Le Meridien", "stars", "5")).category())
                .isEqualTo("premium-hotels");
        assertThat(only(Map.of("leisure", "sports_centre", "sport", "badminton", "name", "Smash Arena")).category())
                .isEqualTo("badminton");
        assertThat(only(Map.of("leisure", "pitch", "name", "Kick Off Turf")).category()).isEqualTo("turfs");
        assertThat(only(Map.of("amenity", "community_centre", "name", "Sri Lakshmi Mahal")).category())
                .isEqualTo("weddings");
    }

    @Test
    void branchNamesWithAndWithoutTheChainsExtraWordMatch() {
        assertThat(OsmSyncService.nameKey("Domino’s Pizza")).isEqualTo(OsmSyncService.nameKey("Domino's"));
        assertThat(OsmSyncService.nameKey("Starbucks Coffee")).isEqualTo(OsmSyncService.nameKey("Starbucks"));
        assertThat(OsmSyncService.nameKey("Cafe")).as("never empty").isEqualTo("cafe");
        assertThat(OsmSyncService.nameKey("Annapoorna")).isNotEqualTo(OsmSyncService.nameKey("Anjappar"));
    }

    @Test
    void twoSpellingsOfOnePlaceMatch() {
        assertSameKey("Rathinam College of Arts & Science", "Rathinam College of Arts and Science");
        assertSameKey("Merlis Hotel, Coimbatore", "Merlis Hotel");
        assertSameKey("Kumaraguru College of Technology", "Kumaraguru College of Technology (KCT)");
        assertSameKey("Saravanampatti Police Station (E3)", "Saravanampatti Police Station");
        assertSameKey("The Residency", "Residency");
        assertThat(OsmSyncService.nameKey("Aravind Eye Hospital (City Centre)")).as("a branch")
                .isNotEqualTo(OsmSyncService.nameKey("Aravind Eye Hospital"));
        assertThat(OsmSyncService.nameKey("Coimbatore Medical College")).as("only at the end")
                .isNotEqualTo(OsmSyncService.nameKey("Medical College"));
        assertThat(OsmSyncService.nameKey("Sandhya Theatre")).as("only whole words").isEqualTo("sandhyatheatre");
        assertThat(OsmSyncService.nameKey("The")).as("never empty").isEqualTo("the");
        assertThat(OsmSyncService.nameKey("Coimbatore")).as("never empty").isEqualTo("coimbatore");
    }

    private static void assertSameKey(String a, String b) {
        assertThat(OsmSyncService.nameKey(a)).isEqualTo(OsmSyncService.nameKey(b));
    }

    @Test
    void namesThatOnlySayWhatAPlaceIsAndAdvertsAreLeftOut() {
        assertThat(OsmSyncService.isUnhelpfulName("Koil", "Temple")).isTrue();
        assertThat(OsmSyncService.isUnhelpfulName("Restaurent", "Restaurant")).isTrue();
        assertThat(OsmSyncService.isUnhelpfulName("Bank Atm", "ATM")).isTrue();
        assertThat(OsmSyncService.isUnhelpfulName("Main Canteen", "Restaurant")).isTrue();
        assertThat(OsmSyncService.isUnhelpfulName("Hardware Shop", "Hardware shop")).isTrue();
        assertThat(OsmSyncService.isUnhelpfulName("stadium", "Stadium")).isTrue();
        assertThat(OsmSyncService.isUnhelpfulName("FIMS Hospitals | Best Multispeciality Hospital In Sonipat",
                "Hospital")).isTrue();
        assertThat(OsmSyncService.isUnhelpfulName("Corporation Park", "Park")).isFalse();
        assertThat(OsmSyncService.isUnhelpfulName("Head Post Office", "Post office")).isFalse();
        assertThat(OsmSyncService.isUnhelpfulName("Amman Temple", "Temple")).isFalse();
        assertThat(OsmSyncService.isUnhelpfulName("Nehru Stadium", "Stadium")).isFalse();
    }

    private static String college(String name) {
        return only(Map.of("amenity", "college", "name", name)).category();
    }

    private static Match only(Map<String, String> tags) {
        Optional<Match> match = OsmCatalog.classify(new HashMap<>(tags));
        assertThat(match).as(tags.toString()).isPresent();
        assertThat(OsmCatalog.categorySlugs()).as("listed in categorySlugs()").contains(match.get().category());
        return match.get();
    }
}
