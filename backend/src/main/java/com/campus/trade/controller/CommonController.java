package com.campus.trade.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.trade.common.BizException;
import com.campus.trade.common.Result;
import com.campus.trade.common.UserContext;
import com.campus.trade.entity.*;
import com.campus.trade.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class CommonController {

    private final CategoryMapper categoryMapper;
    private final AnnouncementMapper announcementMapper;
    private final UserMapper userMapper;
    private final ItemMapper itemMapper;
    private final ReviewMapper reviewMapper;

    /** 分类树：两级 */
    @GetMapping("/categories")
    public Result<List<Map<String, Object>>> categories() {
        List<Category> all = categoryMapper.selectList(
                Wrappers.<Category>lambdaQuery()
                        .eq(Category::getEnabled, 1)
                        .orderByAsc(Category::getSortNo));
        List<Map<String, Object>> roots = new ArrayList<>();
        for (Category c : all) {
            if (c.getParentId() == null) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("categoryId", c.getCategoryId());
                m.put("name", c.getName());
                List<Map<String, Object>> children = new ArrayList<>();
                for (Category sub : all) {
                    if (c.getCategoryId().equals(sub.getParentId())) {
                        Map<String, Object> s = new LinkedHashMap<>();
                        s.put("categoryId", sub.getCategoryId());
                        s.put("name", sub.getName());
                        children.add(s);
                    }
                }
                m.put("children", children);
                roots.add(m);
            }
        }
        return Result.ok(roots);
    }

    @GetMapping("/announcements")
    public Result<List<Announcement>> announcements() {
        return Result.ok(announcementMapper.selectList(
                Wrappers.<Announcement>lambdaQuery()
                        .eq(Announcement::getStatus, 1)
                        .orderByDesc(Announcement::getTopFlag)
                        .orderByDesc(Announcement::getPublishAt)
                        .last("limit 5")));
    }

    /** 公开用户主页：信用、评价、在售数量 */
    @GetMapping("/users/{id}/profile")
    public Result<Map<String, Object>> userProfile(@PathVariable Long id) {
        User u = userMapper.selectById(id);
        if (u == null) {
            throw BizException.notFound("用户不存在");
        }
        List<Review> reviews = reviewMapper.selectList(
                Wrappers.<Review>lambdaQuery()
                        .eq(Review::getToUserId, id)
                        .eq(Review::getVisible, 1)
                        .orderByDesc(Review::getCreatedAt)
                        .last("limit 20"));

        double avg = reviews.stream().mapToInt(Review::getScore).average().orElse(0);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", u.getUserId());
        m.put("nickname", u.getNickname());
        m.put("avatarUrl", u.getAvatarUrl());
        m.put("creditScore", u.getCreditScore());
        m.put("creditLevel", u.getCreditLevel());
        m.put("authStatus", u.getAuthStatus());
        m.put("createdAt", u.getCreatedAt());
        m.put("reviewAvg", Math.round(avg * 10) / 10.0);
        m.put("reviewCount", reviews.size());
        m.put("onSaleCount", itemMapper.selectCount(Wrappers.<Item>lambdaQuery()
                .eq(Item::getSellerId, id).eq(Item::getStatus, 2)));
        m.put("dealCount", itemMapper.selectCount(Wrappers.<Item>lambdaQuery()
                .eq(Item::getSellerId, id).eq(Item::getStatus, 5)));

        List<Map<String, Object>> rv = new ArrayList<>();
        for (Review r : reviews) {
            User from = userMapper.selectById(r.getFromUserId());
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("score", r.getScore());
            x.put("content", r.getContent());
            x.put("fromNickname", from == null ? "匿名用户" : from.getNickname());
            x.put("createdAt", r.getCreatedAt());
            rv.add(x);
        }
        m.put("reviews", rv);
        return Result.ok(m);
    }

    /** 首页统计条：公开、脱敏，只出聚合数字 */
    @GetMapping("/stats/public")
    public Result<Map<String, Object>> publicStats() {
        long onSale = itemMapper.selectCount(
                Wrappers.<Item>lambdaQuery().eq(Item::getStatus, 2));
        long dealCount = itemMapper.selectCount(
                Wrappers.<Item>lambdaQuery().eq(Item::getStatus, 5));
        long userCount = userMapper.selectCount(
                Wrappers.<User>lambdaQuery().eq(User::getStatus, 0));
        long rentCount = itemMapper.selectCount(
                Wrappers.<Item>lambdaQuery().eq(Item::getStatus, 2).eq(Item::getRentEnabled, 1));

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("onSale", onSale);
        m.put("dealCount", dealCount);
        m.put("userCount", userCount);
        m.put("rentCount", rentCount);
        return Result.ok(m);
    }

    /** 图片上传，返回可直接访问的地址（需登录） */
    @PostMapping("/upload")
    public Result<Map<String, String>> upload(@RequestParam("file") MultipartFile file) {
        UserContext.requireUid();
        return Result.ok(saveImage(file));
    }

    /** 注册页证件照上传：注册前尚未登录，仅允许上传证件图片，其余上传仍需登录 */
    @PostMapping("/upload/card")
    public Result<Map<String, String>> uploadCard(@RequestParam("file") MultipartFile file) {
        return Result.ok(saveImage(file));
    }

    private Map<String, String> saveImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BizException.param("文件为空");
        }
        String origin = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String ext = origin.contains(".") ? origin.substring(origin.lastIndexOf('.')).toLowerCase() : ".jpg";
        if (!List.of(".jpg", ".jpeg", ".png", ".gif", ".webp").contains(ext)) {
            throw BizException.param("只支持 jpg/png/gif/webp 图片");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            throw BizException.param("图片不能超过 5MB");
        }
        String name = UUID.randomUUID().toString().replace("-", "") + ext;
        File dir = new File(System.getProperty("user.dir"), "uploads");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new BizException("上传目录创建失败");
        }
        File dest = new File(dir, name);
        try {
            file.transferTo(dest);
        } catch (IOException e) {
            throw new BizException("图片保存失败：" + e.getMessage());
        }
        Map<String, String> m = new LinkedHashMap<>();
        m.put("url", "/uploads/" + name);
        m.put("name", name);
        m.put("uploadedAt", LocalDateTime.now().toString());
        return m;
    }
}
