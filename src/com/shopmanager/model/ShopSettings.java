package com.shopmanager.model;

import com.shopmanager.util.JsonUtil;
import java.util.LinkedHashMap;
import java.util.Map;

public class ShopSettings {
    public String shopName = "مؤسسة البنيان لمواد البناء والأدوات الصحية والكهربائية";
    public String commercialReg = "CR-1402890";
    public String taxNumber = "OM1100293847";
    public String phone = "+968 9200 1122";
    public String address = "المنطقة الصناعية — سلطنة عُمان";
    public String currency = "ر.ع.";
    public double vatRate = 5.0;
    public String invoiceFooter = "البضاعة المباعة ترد أو تستبدل خلال 7 أيام بحالتها الأصلية مع أصل الفاتورة. شكراً لتعاملكم معنا.";

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("shopName", shopName);
        m.put("commercialReg", commercialReg);
        m.put("taxNumber", taxNumber);
        m.put("phone", phone);
        m.put("address", address);
        m.put("currency", currency);
        m.put("vatRate", JsonUtil.round3(vatRate));
        m.put("invoiceFooter", invoiceFooter);
        return m;
    }

    public static ShopSettings fromMap(Map<String, Object> m) {
        ShopSettings s = new ShopSettings();
        s.shopName = JsonUtil.asString(m, "shopName", s.shopName);
        s.commercialReg = JsonUtil.asString(m, "commercialReg", s.commercialReg);
        s.taxNumber = JsonUtil.asString(m, "taxNumber", s.taxNumber);
        s.phone = JsonUtil.asString(m, "phone", s.phone);
        s.address = JsonUtil.asString(m, "address", s.address);
        s.currency = JsonUtil.asString(m, "currency", s.currency);
        s.vatRate = JsonUtil.asDouble(m, "vatRate", s.vatRate);
        s.invoiceFooter = JsonUtil.asString(m, "invoiceFooter", s.invoiceFooter);
        return s;
    }
}
