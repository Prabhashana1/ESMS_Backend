package lk.megasupply.esms_backend.service;

import lk.megasupply.esms_backend.dto.ShopLocationDto;
import lk.megasupply.esms_backend.dto.ShopLocationRequestDto;

public interface ShopLocationService {

    ShopLocationDto getShopLocation();

    ShopLocationDto saveOrUpdateShopLocation(ShopLocationRequestDto dto);
}