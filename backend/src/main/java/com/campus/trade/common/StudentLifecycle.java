package com.campus.trade.common;

import com.campus.trade.entity.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * 学籍生命周期：根据学号判断是否已毕业。
 *
 * <p>本校学号为 10 位数字，第 3-4 位是入学年份后两位（如 3224003077 → 2024 年 9 月入学），
 * 四年制：毕业年份 = 入学年份 + 4，从毕业年份 7 月 1 日起视为已毕业。
 * 已毕业账号只能浏览，不能发布或交易。
 * 非 10 位学号（历史演示账号 20210001、测试账号等）不套用该规则；管理员不受限。
 */
@Component
public class StudentLifecycle {

    /** 学号总长度 */
    private static final int STUDENT_NO_LENGTH = 10;
    /** 入学年份后两位在学号中的起始下标（第 3-4 位） */
    private static final int YEAR_START_INDEX = 2;

    /** 学制年数，默认四年制 */
    @Value("${campus.student.years:4}")
    private int years;

    /** 毕业生效月份（默认 7 月，即夏季毕业） */
    @Value("${campus.student.graduation-month:7}")
    private int graduationMonth;

    /** 毕业生效日（默认 1 日） */
    @Value("${campus.student.graduation-day:1}")
    private int graduationDay;

    /**
     * 解析入学年份；无法识别（非 10 位纯数字、年份不合法）时返回 null，表示不套用毕业限制。
     */
    public Integer enrollYear(String studentNo) {
        if (studentNo == null) {
            return null;
        }
        String s = studentNo.trim();
        if (s.length() != STUDENT_NO_LENGTH) {
            return null;
        }
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) {
                return null;
            }
        }
        int yy;
        try {
            yy = Integer.parseInt(s.substring(YEAR_START_INDEX, YEAR_START_INDEX + 2));
        } catch (NumberFormatException e) {
            return null;
        }
        int year = 2000 + yy;
        // 入学年份不能晚于当前年份（如 "2029" 级在当前年份之前尚未入学，视为无法识别）
        if (year > LocalDate.now().getYear()) {
            return null;
        }
        return year;
    }

    /** 毕业年份；无法识别学号时返回 null */
    public Integer graduationYear(String studentNo) {
        Integer y = enrollYear(studentNo);
        return y == null ? null : y + years;
    }

    /** 是否已毕业（管理员除外） */
    public boolean isGraduated(User user) {
        if (user == null || Integer.valueOf(9).equals(user.getRole())) {
            return false;
        }
        Integer gradYear = graduationYear(user.getStudentNo());
        if (gradYear == null) {
            return false;
        }
        LocalDate cutoff = LocalDate.of(gradYear, graduationMonth, graduationDay);
        return !LocalDate.now().isBefore(cutoff);
    }

    /** 已毕业账号禁止参与交易；未毕业/无法识别学号时直接放行 */
    public void assertCanTrade(User user, String action) {
        if (!isGraduated(user)) {
            return;
        }
        Integer gradYear = graduationYear(user.getStudentNo());
        throw new BizException(40320,
                "你已于 " + gradYear + " 年毕业，账号仅支持浏览，无法" + action);
    }
}
