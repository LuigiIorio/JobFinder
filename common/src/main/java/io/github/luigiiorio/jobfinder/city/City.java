package io.github.luigiiorio.jobfinder.city;

/**
 * A city or a town of the list.
 *
 * @param id         the number of the city on GeoNames: the same in every language, and it never changes
 * @param name       the one to show
 * @param country    its ISO code
 * @param region     to tell it from another one with the same name in the same country, null if GeoNames does not say it
 * @param population 0 if GeoNames does not know it
 */
public record City(int id, String name, String country, String region, int population) {
}
