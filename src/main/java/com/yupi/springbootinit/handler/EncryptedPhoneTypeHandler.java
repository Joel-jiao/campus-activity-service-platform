package com.yupi.springbootinit.handler;

import com.yupi.springbootinit.manager.PhoneCryptoManager;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * 手机号列透明加解密 TypeHandler（SEC-10）
 * <p>
 * 写入非空值加密为 {@code v1:} 密文，读取非空值解密为明文；null 原样透传。
 * MyBatis 通过默认构造器实例化 TypeHandler，无法直接注入 Spring Bean，
 * 由 {@link PhoneCryptoManager} 构造期调用 {@link #setCryptoManager(PhoneCryptoManager)} 完成绑定。
 *
 * @author campus-activity-service-platform
 */
public class EncryptedPhoneTypeHandler extends BaseTypeHandler<String> {

    /**
     * 由 PhoneCryptoManager 构造期绑定的单例
     */
    private static volatile PhoneCryptoManager phoneCryptoManager;

    /**
     * 绑定加解密管理器
     *
     * @param manager 手机号加密管理器
     */
    public static void setCryptoManager(PhoneCryptoManager manager) {
        phoneCryptoManager = manager;
    }

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, String parameter, JdbcType jdbcType)
            throws SQLException {
        ps.setString(i, requireManager().encrypt(parameter));
    }

    @Override
    public String getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return decryptIfPresent(rs.getString(columnName));
    }

    @Override
    public String getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return decryptIfPresent(rs.getString(columnIndex));
    }

    @Override
    public String getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return decryptIfPresent(cs.getString(columnIndex));
    }

    /**
     * 读取值解密，null 原样返回
     *
     * @param stored 库中存储值
     * @return 明文
     */
    private String decryptIfPresent(String stored) {
        if (stored == null) {
            return null;
        }
        return requireManager().decrypt(stored);
    }

    /**
     * 获取已绑定的加解密管理器
     *
     * @return PhoneCryptoManager
     */
    private static PhoneCryptoManager requireManager() {
        PhoneCryptoManager manager = phoneCryptoManager;
        if (manager == null) {
            throw new IllegalStateException("手机号加解密组件未初始化");
        }
        return manager;
    }
}
