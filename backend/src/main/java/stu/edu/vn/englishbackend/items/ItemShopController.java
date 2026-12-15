package stu.edu.vn.englishbackend.items;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import stu.edu.vn.englishbackend.api.ApiError;

@RestController
@RequestMapping("/api/v1/me/item-shop")
@SecurityRequirement(name = "bearerAuth")
public class ItemShopController {
    private final ItemShopService shop;

    public ItemShopController(ItemShopService shop) {
        this.shop = shop;
    }

    @ExceptionHandler(ItemShopService.PurchaseRejected.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError rejected(ItemShopService.PurchaseRejected error) {
        return new ApiError(error.code, error.getMessage());
    }

    @PostMapping("/snapshot")
    public ItemShopService.Stock current(@AuthenticationPrincipal Jwt jwt) {
        return shop.current(Long.parseLong(jwt.getSubject()));
    }

    @PutMapping("/streak-freeze/purchases/{purchaseId}")
    public ItemShopService.Stock buy(@AuthenticationPrincipal Jwt jwt,
            @PathVariable @Pattern(regexp = "[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
            String purchaseId, @RequestParam(required = false) @Positive Integer expectedPrice) {
        return shop.buy(Long.parseLong(jwt.getSubject()), UUID.fromString(purchaseId), expectedPrice);
    }
}
