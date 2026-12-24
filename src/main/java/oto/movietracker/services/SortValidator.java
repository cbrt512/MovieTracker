package oto.movietracker.services;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import oto.movietracker.exceptions.BadRequestException;

import java.util.ArrayList;
import java.util.List;

/** Checks the page and sort that the client asks for, before they reach a query. */
public final class SortValidator {

    private SortValidator() {
    }

    /**
     * Only the listed fields may sort: otherwise a client could sort by the password hash and learn about it.
     * {@code id} is added last: rows with equal values keep their order, so no row is on two pages or on none.
     */
    public static Pageable check(Pageable pageable, List<String> allowedFields) {
        checkPageNumber(pageable);
        List<Sort.Order> orders = new ArrayList<>();
        for (Sort.Order order : pageable.getSort()) {
            if (!allowedFields.contains(order.getProperty())) {
                throw new BadRequestException("Cannot sort by '" + order.getProperty()
                        + "'. Allowed: " + String.join(", ", allowedFields));
            }
            // A new order has only field and direction, without extras such as "ignorecase"
            orders.add(new Sort.Order(order.getDirection(), order.getProperty()));
        }
        orders.add(Sort.Order.asc("id"));
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(orders));
    }

    /** For a query that has its own order. */
    public static Pageable checkUnsorted(Pageable pageable) {
        checkPageNumber(pageable);
        if (pageable.getSort().isSorted()) {
            throw new BadRequestException("This list has a fixed order and cannot be sorted");
        }
        return pageable;
    }

    /** JPA counts the skipped rows with an int. */
    private static void checkPageNumber(Pageable pageable) {
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            throw new BadRequestException("The page number is too high");
        }
    }
}
