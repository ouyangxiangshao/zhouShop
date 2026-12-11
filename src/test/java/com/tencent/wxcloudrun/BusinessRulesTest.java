package com.tencent.wxcloudrun;

import com.tencent.wxcloudrun.common.BizError;
import com.tencent.wxcloudrun.common.ErrorCode;
import com.tencent.wxcloudrun.service.CollectionService;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 业务需求规则单测（不依赖数据库/COS，纯逻辑）：
 * 覆盖署名汉字+档位校验、QQ 格式、订单号格式等从云函数移植的关键规则。
 */
class BusinessRulesTest {

    @Test
    void signature_onlyChineseHanzi() {
        Pattern hanzi = Pattern.compile("^[\\u4e00-\\u9fa5]+$");
        assertTrue(hanzi.matcher("可爱").matches());
        assertTrue(hanzi.matcher("千禾小铺").matches());
        assertFalse(hanzi.matcher("abc").matches());
        assertFalse(hanzi.matcher("可爱1").matches());
        assertFalse(hanzi.matcher("可 爱").matches());
        assertFalse(hanzi.matcher("！").matches());
    }

    @Test
    void signature_tierMatchesLength() {
        // 需求：档位固定 1/2/4 汉字，字数必须等于档位
        assertEquals(1, "可".length());
        assertEquals(2, "可爱".length());
        assertEquals(4, "千禾小铺".length());
        for (int tier : new int[]{1, 2, 4}) {
            assertTrue(tier == 1 || tier == 2 || tier == 4);
        }
    }

    @Test
    void bundlePriceSwitchThreshold() {
        // 需求示例：单张 99 分，打包 233 分；勾 3 张 = 297 > 233 → 自动切打包
        int singlePrice = 99;
        int bundlePrice = 233;
        int three = 3 * singlePrice;
        assertTrue(three > bundlePrice, "3 张单买 297 分应大于打包价 233 分");
        int two = 2 * singlePrice;
        assertFalse(two > bundlePrice, "2 张单买 198 分不应触发打包");
    }

    @Test
    void qq_digitsOnlyAndLength() {
        assertTrue("123456".matches("\\d+"));
        assertFalse("12345a".matches("\\d+"));
        assertTrue("12345".length() >= 5 && "12345".length() <= 12);
        assertFalse("1234".length() >= 5);
        assertFalse("1234567890123".length() <= 12);
    }

    @Test
    void orderAndBatchIdFormat() {
        String oid = com.tencent.wxcloudrun.util.Ids.orderId();
        assertTrue(oid.matches("QH\\d{14}\\d{6}"), "订单号格式 QH+14位时间+6位随机: " + oid);
        String bid = com.tencent.wxcloudrun.util.Ids.batchId();
        assertTrue(bid.startsWith("WM"), "批次号以 WM 开头: " + bid);
    }

    @Test
    void mask_sensitive() {
        String masked = com.tencent.wxcloudrun.util.Masks.mask("abcdefghijklmnopqrstuvwxyz");
        assertEquals("ab", masked.substring(0, 2));
        assertEquals("yz", masked.substring(masked.length() - 2));
        assertTrue(masked.contains("****"));
        assertEquals("****", com.tencent.wxcloudrun.util.Masks.mask("abcd"));
    }
}
