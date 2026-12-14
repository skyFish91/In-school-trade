package com.campus.trade;

import com.campus.trade.entity.Category;
import com.campus.trade.entity.Item;
import com.campus.trade.entity.PickupPoint;
import com.campus.trade.entity.User;
import com.campus.trade.mapper.CategoryMapper;
import com.campus.trade.mapper.ItemMapper;
import com.campus.trade.mapper.PickupPointMapper;
import com.campus.trade.mapper.UserMapper;
import com.campus.trade.service.ItemService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 核心交易链路集成测试。
 *
 * <p>覆盖三条主链路：
 * <ol>
 *   <li>下单 → 卖家确认 → 登记投放 → 买家核销（状态机 0→1→2→3，物品 2→3→5）</li>
 *   <li>议价被接受后下单，金额取报价而非挂牌价</li>
 *   <li>换物被接受后生成换物单，双方物品同时锁定</li>
 * </ol>
 *
 * <p>测试自建用户与物品，整个方法包在事务里，跑完回滚，不污染演示数据。
 * 依赖本机 MySQL 的 {@code campus_transactions} 库已按 {@code db/01-schema.sql} 建表。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("核心交易链路")
class CoreFlowIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private ItemMapper itemMapper;

    @Autowired
    private CategoryMapper categoryMapper;

    @Autowired
    private PickupPointMapper pickupPointMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User buyer;
    private User seller;
    private User swapper;

    private Item itemA;
    private Item itemB;

    private Long pointId;

    private String buyerToken;
    private String sellerToken;
    private String swapperToken;

    @BeforeEach
    void setUp() throws Exception {
        long base = System.nanoTime() % 10_000_000L;
        Long categoryId = ensureCategory();
        pointId = ensurePickupPoint().getPointId();

        buyer = newUser("9" + num(base, 7) + "1", "测试买家", 1);
        seller = newUser("9" + num(base, 7) + "2", "测试卖家", 2);
        swapper = newUser("9" + num(base, 7) + "3", "换物卖家", 2);

        itemA = newItem(seller.getUserId(), categoryId, "测试商品A", "100.00");
        itemB = newItem(swapper.getUserId(), categoryId, "测试商品B", "80.00");

        buyerToken = login(buyer.getStudentNo());
        sellerToken = login(seller.getStudentNo());
        swapperToken = login(swapper.getStudentNo());
    }

    // ------------------------------------------------------------------ 链路一

    @Test
    @DisplayName("下单 → 确认 → 投放 → 核销，状态机与物品状态全程联动")
    void orderLifecycle() throws Exception {
        long orderId = ok(call(post("/api/orders"), buyerToken,
                Map.of("itemId", itemA.getItemId(), "remark", "测试预定"))).path("orderId").asLong();

        assertTrue(orderId > 0, "应返回订单号");
        assertEquals(0, orderStatus(orderId), "下单后订单应为 0 待卖家确认");
        assertEquals(ItemService.RESERVED, itemStatus(itemA.getItemId()), "下单后物品应锁定为已预定");
        assertEquals(0, new BigDecimal("100.00").compareTo(orderAmount(orderId)), "订单金额应取挂牌价");

        // 只有卖家能确认，买家越权应被拒
        assertNotEquals(0, call(put("/api/orders/" + orderId + "/confirm"), buyerToken, null).path("code").asInt(),
                "买家确认自己下的单应被拒绝");

        ok(call(put("/api/orders/" + orderId + "/confirm"), sellerToken, null));
        assertEquals(1, orderStatus(orderId), "确认后订单应为 1 已预定");

        JsonNode delivered = ok(call(post("/api/orders/" + orderId + "/deliver"), sellerToken,
                Map.of("pointId", pointId, "photoUrl", "/uploads/test-deliver.svg")));
        String code = delivered.path("pickupCode").asText();
        assertEquals(2, orderStatus(orderId), "投放后订单应为 2 已投放");
        assertTrue(code.matches("\\d{6}"), "取件码应为 6 位数字，实际：" + code);

        // 错误取件码不能核销
        String wrong = code.equals("000000") ? "111111" : "000000";
        assertNotEquals(0, call(post("/api/orders/" + orderId + "/pickup"), buyerToken,
                Map.of("code", wrong)).path("code").asInt(), "错误取件码应被拒绝");

        ok(call(post("/api/orders/" + orderId + "/pickup"), buyerToken, Map.of("code", code)));
        assertEquals(3, orderStatus(orderId), "核销后订单应为 3 已完成");
        assertEquals(ItemService.SOLD, itemStatus(itemA.getItemId()), "核销后物品应为已售出");

        // 双方信用分 +3（初值 100）
        assertEquals(103, creditScore(buyer.getUserId()), "买家信用分应 +3");
        assertEquals(103, creditScore(seller.getUserId()), "卖家信用分应 +3");

        // 重复核销必须被拒
        assertNotEquals(0, call(post("/api/orders/" + orderId + "/pickup"), buyerToken,
                Map.of("code", code)).path("code").asInt(), "重复核销应被拒绝");
    }

    // ------------------------------------------------------------------ 链路二

    @Test
    @DisplayName("议价被接受后下单，订单金额取报价 ¥70 而非挂牌价 ¥100")
    void bargainOrder() throws Exception {
        long sessionId = ok(call(post("/api/chat/sessions"), buyerToken,
                Map.of("itemId", itemA.getItemId()))).path("sessionId").asLong();

        JsonNode quote = ok(call(post("/api/chat/sessions/" + sessionId + "/bargains"), buyerToken,
                Map.of("price", 70)));
        long bargainId = quote.path("bargainId").asLong();
        assertEquals(0, quote.path("status").asInt(), "新报价应为 0 待回应");

        // 未接受的报价不能用来下单
        assertNotEquals(0, call(post("/api/orders"), buyerToken,
                Map.of("itemId", itemA.getItemId(), "bargainId", bargainId)).path("code").asInt(),
                "报价未接受时下单应被拒绝");

        JsonNode accepted = ok(call(put("/api/chat/bargains/" + bargainId + "/respond"), sellerToken,
                Map.of("action", "accept")));
        assertEquals(1, accepted.path("status").asInt(), "接受后报价应为 1 已接受");

        long orderId = ok(call(post("/api/orders"), buyerToken,
                Map.of("itemId", itemA.getItemId(), "bargainId", bargainId))).path("orderId").asLong();

        assertEquals(0, new BigDecimal("70").compareTo(orderAmount(orderId)),
                "订单金额应取议价 ¥70，实际：" + orderAmount(orderId));
        assertEquals(bargainId, orderBargainId(orderId), "订单应记录议价来源");
    }

    // ------------------------------------------------------------------ 链路三

    @Test
    @DisplayName("换物被接受后生成 trade_type=3 的订单，双方物品同时锁定")
    void swapAcceptCreatesOrder() throws Exception {
        JsonNode intent = ok(call(post("/api/swaps"), swapperToken,
                Map.of("wantItemId", itemA.getItemId(),
                        "giveItemId", itemB.getItemId(),
                        "priceDiff", 10)));
        long intentId = intent.path("intentId").asLong();
        assertEquals(0, intent.path("status").asInt(), "新换物请求应为 0 待回应");

        // 非物品所有者不能回应
        assertNotEquals(0, call(put("/api/swaps/" + intentId + "/respond"), buyerToken,
                Map.of("action", "accept")).path("code").asInt(), "非物品所有者回应应被拒绝");

        // 同一请求重复发起应被拦截
        assertNotEquals(0, call(post("/api/swaps"), swapperToken,
                Map.of("wantItemId", itemA.getItemId(), "giveItemId", itemB.getItemId())).path("code").asInt(),
                "重复发起换物应被拦截");

        JsonNode accepted = ok(call(put("/api/swaps/" + intentId + "/respond"), sellerToken,
                Map.of("action", "accept")));
        assertEquals(3, accepted.path("status").asInt(), "接受后换物请求应为 3 已接受");

        long orderId = accepted.path("orderId").asLong();
        assertTrue(orderId > 0, "接受后应生成订单");
        assertEquals(3, orderTradeType(orderId), "带差价的换物应生成 trade_type=3");
        assertEquals(0, new BigDecimal("10").compareTo(orderAmount(orderId)), "订单金额应等于差价");
        assertEquals(ItemService.RESERVED, itemStatus(itemA.getItemId()), "被换物品应锁定");
        assertEquals(ItemService.RESERVED, itemStatus(itemB.getItemId()), "换出物品应锁定");
    }

    // ------------------------------------------------------------------ 测试数据构造

    private User newUser(String studentNo, String nickname, int role) {
        User u = new User();
        u.setStudentNo(studentNo);
        u.setNickname(nickname);
        u.setPhone("139" + studentNo.substring(1));
        u.setPasswordHash(passwordEncoder.encode("123456"));
        u.setRole(role);
        u.setCreditScore(100);
        u.setCreditLevel(2);
        u.setAuthStatus(2);
        u.setStatus(0);
        u.setCreatedAt(LocalDateTime.now());
        u.setUpdatedAt(LocalDateTime.now());
        userMapper.insert(u);
        return u;
    }

    private Item newItem(Long sellerId, Long categoryId, String title, String price) {
        Item it = new Item();
        it.setSellerId(sellerId);
        it.setCategoryId(categoryId);
        it.setTitle(title);
        it.setDescription("集成测试用数据");
        it.setPrice(new BigDecimal(price));
        it.setConditionLevel(2);
        it.setStatus(ItemService.ON_SALE);
        it.setViewCount(0);
        it.setPublishedAt(LocalDateTime.now());
        it.setCreatedAt(LocalDateTime.now());
        it.setUpdatedAt(LocalDateTime.now());
        itemMapper.insert(it);
        return it;
    }

    private Long ensureCategory() {
        List<Category> exist = categoryMapper.selectList(Wrappers.<Category>lambdaQuery().last("limit 1"));
        if (!exist.isEmpty()) {
            return exist.get(0).getCategoryId();
        }
        Category c = new Category();
        c.setName("测试分类");
        c.setParentId(null);
        c.setSortNo(0);
        c.setEnabled(1);
        c.setCreatedAt(LocalDateTime.now());
        categoryMapper.insert(c);
        return c.getCategoryId();
    }

    private PickupPoint ensurePickupPoint() {
        List<PickupPoint> exist = pickupPointMapper.selectList(
                Wrappers.<PickupPoint>lambdaQuery().eq(PickupPoint::getStatus, 1).last("limit 1"));
        if (!exist.isEmpty()) {
            return exist.get(0);
        }
        PickupPoint p = new PickupPoint();
        p.setName("测试自提点");
        p.setBuilding("测试楼");
        p.setLongitude(BigDecimal.ZERO);
        p.setLatitude(BigDecimal.ZERO);
        p.setOpenSlots("08:00-20:00");
        p.setPriority(1);
        p.setStatus(1);
        p.setCreatedAt(LocalDateTime.now());
        p.setUpdatedAt(LocalDateTime.now());
        pickupPointMapper.insert(p);
        return p;
    }

    // ------------------------------------------------------------------ 会话与断言工具

    private String login(String account) throws Exception {
        return ok(call(post("/api/auth/login"), null,
                Map.of("account", account, "password", "123456"))).path("token").asText();
    }

    /** 发请求并返回解析后的响应体；token 为 null 表示匿名 */
    private JsonNode call(MockHttpServletRequestBuilder rb, String token, Object body) throws Exception {
        if (token != null) {
            rb = rb.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            rb = rb.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        String raw = mvc.perform(rb)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return json.readTree(raw);
    }

    /** 断言 code = 0 并取出 data */
    private JsonNode ok(JsonNode resp) {
        assertEquals(0, resp.path("code").asInt(),
                "接口返回失败：" + resp.path("message").asText());
        return resp.path("data");
    }

    private static String num(long value, int width) {
        return String.format("%0" + width + "d", value);
    }

    // 断言直接读库，绕开 MyBatis 一级缓存，避免读到事务内的旧值

    private int orderStatus(long orderId) {
        return jdbc.queryForObject("SELECT status FROM t_order WHERE order_id = ?", Integer.class, orderId);
    }

    private BigDecimal orderAmount(long orderId) {
        return jdbc.queryForObject("SELECT amount FROM t_order WHERE order_id = ?", BigDecimal.class, orderId);
    }

    private int orderTradeType(long orderId) {
        return jdbc.queryForObject("SELECT trade_type FROM t_order WHERE order_id = ?", Integer.class, orderId);
    }

    private Long orderBargainId(long orderId) {
        return jdbc.queryForObject("SELECT bargain_id FROM t_order WHERE order_id = ?", Long.class, orderId);
    }

    private int itemStatus(long itemId) {
        return jdbc.queryForObject("SELECT status FROM t_item WHERE item_id = ?", Integer.class, itemId);
    }

    private int creditScore(long userId) {
        return jdbc.queryForObject("SELECT credit_score FROM t_user WHERE user_id = ?", Integer.class, userId);
    }
}
