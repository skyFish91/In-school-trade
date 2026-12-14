package com.campus.trade.config;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.trade.entity.*;
import com.campus.trade.mapper.*;
import com.campus.trade.service.CreditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 首次启动写入演示数据（账号 + 示例物品）。
 * 已存在用户时不重复写入，可通过 campus.seed.enabled=false 关闭。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "campus.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements CommandLineRunner {

    private final UserMapper userMapper;
    private final ItemMapper itemMapper;
    private final ItemImageMapper itemImageMapper;
    private final TagMapper tagMapper;
    private final ItemTagMapper itemTagMapper;
    private final RealnameAuthMapper realnameAuthMapper;
    private final PasswordEncoder passwordEncoder;

    private static final String PWD = "123456";

    @Override
    public void run(String... args) {
        Long exist = userMapper.selectCount(null);
        if (exist != null && exist > 0) {
            log.info("已存在 {} 个用户，跳过演示数据初始化", exist);
            return;
        }
        log.info("开始初始化演示数据…");

        User admin = user("10000000", "平台管理员", "13800000000", 9, 2);
        User seller1 = user("20210001", "陈同学", "13800000001", 2, 2);
        User seller2 = user("20210002", "李同学", "13800000002", 2, 2);
        User seller3 = user("20210004", "赵同学", "13800000004", 2, 0);
        User buyer = user("20210003", "王同学", "13800000003", 1, 2);

        // 已实名用户补认证记录，保证后台审核列表有历史数据
        for (User u : List.of(admin, seller1, seller2, buyer)) {
            RealnameAuth a = new RealnameAuth();
            a.setUserId(u.getUserId());
            a.setStudentNo(u.getStudentNo());
            a.setRealName(u.getNickname().replace("同学", "").replace("平台管理员", "洪老师"));
            a.setCardImageUrl("/uploads/idcard-demo.svg");
            a.setStatus(1);
            a.setAuditorId(admin.getUserId());
            a.setAuditedAt(LocalDateTime.now());
            realnameAuthMapper.insert(a);
        }
        // 一条待审核申请，让后台有活可干
        RealnameAuth pending = new RealnameAuth();
        pending.setUserId(seller3.getUserId());
        pending.setStudentNo(seller3.getStudentNo());
        pending.setRealName("赵晓明");
        pending.setCardImageUrl("/uploads/idcard-demo.svg");
        pending.setStatus(0);
        realnameAuthMapper.insert(pending);

        // ---- 示例物品 ----
        item(seller1, 11L, "高等数学（第七版）上下册", "大一高数教材，笔记工整，无破损，两本一起出。", "18.00", 2, 2,
                "math.svg", List.of("教材", "高数", "大一"));
        item(seller1, 12L, "数据结构与算法分析（C 语言版）", "信管专业课教材，重点章节有标注，含课后习题答案手抄本。", "25.00", 3, 2,
                "book-ds.svg", List.of("专业课", "数据结构"));
        item(seller1, 23L, "索尼 WH-1000XM4 头戴降噪耳机", "自用一年，功能正常，耳罩有轻微使用痕迹，附原装收纳盒。", "780.00", 2, 2,
                "headphone.svg", List.of("耳机", "降噪", "索尼"));
        item(seller2, 21L, "iPad 第 9 代 64G WiFi 版", "毕业出，外观九成新，送保护壳和钢化膜，可当面验机。", "1350.00", 2, 2,
                "ipad.svg", List.of("平板", "iPad"));
        item(seller2, 31L, "宿舍小冰箱 海尔 50L", "宿舍自用一学年，制冷正常，声音小，毕业带不走低价出。", "260.00", 3, 2,
                "fridge.svg", List.of("宿舍电器", "冰箱"));
        item(seller2, 41L, "李宁羽毛球拍 双拍套装", "打了没几次，线还很紧，送 3 个球。", "95.00", 2, 2,
                "badminton.svg", List.of("羽毛球", "运动"));
        item(seller1, 43L, "捷安特 ATX 山地车", "车况良好，刚换过刹车皮，带锁。仅限校内交易。", "520.00", 3, 2,
                "bike.svg", List.of("自行车", "山地车"));
        item(seller1, 32L, "宿舍折叠收纳箱 三件套", "搬宿舍买的，用了两个月，无破损。", "35.00", 2, 2,
                "storage.svg", List.of("收纳", "宿舍"));
        item(seller2, 13L, "考研英语真题解析（2010-2023）", "全套，做过一部分，答案单独装订。", "42.00", 3, 2,
                "kaoyan.svg", List.of("考研", "英语"));
        item(seller2, 62L, "辉柏嘉 48 色水溶彩铅", "画过几次，笔都是完整的，附削笔器。", "68.00", 2, 2,
                "pencil.svg", List.of("绘画", "彩铅"));

        // 一件待审核 + 一件已下架，方便演示审核和下架
        Long pendingItemId = item(seller1, 53L, "耐克运动鞋 42 码", "买大了一码，只试穿过一次，几乎全新。", "320.00", 2, 1,
                "shoes.svg", List.of("运动鞋", "耐克"));
        item(seller2, 33L, "洗衣液 2L 未开封", "囤多了用不完，未开封。", "15.00", 1, 4,
                "detergent.svg", List.of("日用品"));

        log.info("演示数据初始化完成：5 个账号，12 件物品（含 1 件待审核 #{}）", pendingItemId);
        log.info("测试账号：admin/123456（管理员）、20210001/123456（卖家）、20210003/123456（买家）");
    }

    private User user(String studentNo, String nickname, String phone, int role, int authStatus) {
        User u = new User();
        u.setStudentNo(studentNo);
        u.setNickname(nickname);
        u.setPhone(phone);
        u.setPasswordHash(passwordEncoder.encode(PWD));
        u.setRole(role);
        u.setCreditScore(role == 9 ? 120 : 100);
        u.setCreditLevel(CreditService.levelOf(u.getCreditScore()));
        u.setAuthStatus(authStatus);
        u.setStatus(0);
        userMapper.insert(u);
        return u;
    }

    private Long item(User seller, Long categoryId, String title, String desc, String price,
                      int condition, int status, String img, List<String> tags) {
        Item it = new Item();
        it.setSellerId(seller.getUserId());
        it.setCategoryId(categoryId);
        it.setTitle(title);
        it.setDescription(desc);
        it.setPrice(new BigDecimal(price));
        it.setConditionLevel(condition);
        it.setStatus(status);
        it.setViewCount((int) (Math.random() * 120) + 10);
        it.setPublishedAt(status == 1 ? null : LocalDateTime.now().minusDays((long) (Math.random() * 10)));
        itemMapper.insert(it);

        ItemImage image = new ItemImage();
        image.setItemId(it.getItemId());
        image.setUrl("/uploads/item-" + img.replace(".svg", ".jpg"));
        image.setSortNo(0);
        image.setCoverFlag(1);
        itemImageMapper.insert(image);

        for (String name : tags) {
            Tag tag = tagMapper.selectOne(
                    Wrappers.<Tag>lambdaQuery().eq(Tag::getName, name).last("limit 1"));
            if (tag == null) {
                tag = new Tag();
                tag.setName(name);
                tag.setRefCount(1);
                tagMapper.insert(tag);
            } else {
                tag.setRefCount((tag.getRefCount() == null ? 0 : tag.getRefCount()) + 1);
                tagMapper.updateById(tag);
            }
            ItemTag rel = new ItemTag();
            rel.setItemId(it.getItemId());
            rel.setTagId(tag.getTagId());
            itemTagMapper.insert(rel);
        }
        return it.getItemId();
    }
}
