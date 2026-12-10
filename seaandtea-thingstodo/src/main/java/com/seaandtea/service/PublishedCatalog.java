package com.seaandtea.service;

import com.seaandtea.config.CatalogCaching.CacheCatalogSource;
import com.seaandtea.entity.Activity;
import com.seaandtea.entity.Destination;
import com.seaandtea.entity.Event;
import com.seaandtea.entity.Restaurant;
import com.seaandtea.entity.ThingStatus;
import com.seaandtea.repository.ActivityRepository;
import com.seaandtea.repository.EventRepository;
import com.seaandtea.repository.RestaurantRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * One cached copy of the published catalogue. List and detail reads filter this
 * instead of repeating the same table load for every search.
 */
@Service
public class PublishedCatalog {

    private final ActivityRepository activityRepository;
    private final EventRepository eventRepository;
    private final RestaurantRepository restaurantRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public PublishedCatalog(ActivityRepository activityRepository,
                            EventRepository eventRepository,
                            RestaurantRepository restaurantRepository) {
        this.activityRepository = activityRepository;
        this.eventRepository = eventRepository;
        this.restaurantRepository = restaurantRepository;
    }

    @CacheCatalogSource
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public List<Activity> activities() {
        List<Activity> rows = activityRepository.findByStatus(ThingStatus.PUBLISHED);
        rows.forEach(this::release);
        return List.copyOf(rows);
    }

    @CacheCatalogSource
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public List<Event> events() {
        List<Event> rows = eventRepository.findByStatus(ThingStatus.PUBLISHED);
        rows.forEach(this::release);
        return List.copyOf(rows);
    }

    @CacheCatalogSource
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public List<Restaurant> restaurants() {
        List<Restaurant> rows = restaurantRepository.findByStatus(ThingStatus.PUBLISHED);
        rows.forEach(this::release);
        return List.copyOf(rows);
    }

    private void release(Activity activity) {
        touch(activity.getDestination());
        Activity alternative = activity.getSeasonalAlternative();
        if (alternative != null) {
            alternative.getSlug();
            alternative.getTitle();
            alternative.getStatus();
            // This activity may point at another row in the same list. Detaching that
            // row here drops its season months before its own release can copy them.
        }
        activity.getSeasonMonths().size();
        activity.getTourCategories().size();
        activity.getNearbyDestinations().forEach(this::touch);
        activity.getImages().size();
        activity.getSources().size();
        var seasonMonths = new ArrayList<>(activity.getSeasonMonths());
        var tourCategories = new HashSet<>(activity.getTourCategories());
        var nearby = new HashSet<>(activity.getNearbyDestinations());
        var images = new ArrayList<>(activity.getImages());
        var sources = new ArrayList<>(activity.getSources());
        entityManager.detach(activity);
        activity.setSeasonMonths(seasonMonths);
        activity.setTourCategories(tourCategories);
        activity.setNearbyDestinations(nearby);
        activity.setImages(images);
        activity.setSources(sources);
    }

    private void release(Event event) {
        touch(event.getDestination());
        event.getTags().size();
        event.getOccurrences().size();
        event.getImages().size();
        event.getSources().size();
        var tags = new HashSet<>(event.getTags());
        var occurrences = new ArrayList<>(event.getOccurrences());
        var images = new ArrayList<>(event.getImages());
        var sources = new ArrayList<>(event.getSources());
        entityManager.detach(event);
        event.setTags(tags);
        event.setOccurrences(occurrences);
        event.setImages(images);
        event.setSources(sources);
    }

    private void release(Restaurant restaurant) {
        touch(restaurant.getDestination());
        restaurant.getCuisines().size();
        restaurant.getDietary().size();
        restaurant.getImages().size();
        restaurant.getSources().size();
        var cuisines = new HashSet<>(restaurant.getCuisines());
        var dietary = new HashSet<>(restaurant.getDietary());
        var images = new ArrayList<>(restaurant.getImages());
        var sources = new ArrayList<>(restaurant.getSources());
        entityManager.detach(restaurant);
        restaurant.setCuisines(cuisines);
        restaurant.setDietary(dietary);
        restaurant.setImages(images);
        restaurant.setSources(sources);
    }

    private void touch(Destination destination) {
        if (destination == null) {
            return;
        }
        destination.getId();
        destination.getSlug();
        destination.getName();
        destination.getRegion();
        destination.getHeroImageUrl();
        entityManager.detach(destination);
    }
}
