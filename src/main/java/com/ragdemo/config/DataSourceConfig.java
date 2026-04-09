package com.ragdemo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.util.StreamUtils;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * SQLite 数据源：库文件位于 {@code rag.project-root}/{@code rag.sqlite-filename}，与 Python 版「根目录 rag_demo.db」约定一致。
 * <p>启动时执行 {@code schema.sql} 建表（{@code IF NOT EXISTS}），便于全新环境开箱。</p>
 */
@Configuration
public class DataSourceConfig {

    @Bean
    public DataSource dataSource(RagProperties props) throws Exception {
        Path db = Path.of(props.getProjectRoot()).resolve(props.getSqliteFilename()).normalize();
        Path parent = db.getParent();
        if (parent != null) {
            java.nio.file.Files.createDirectories(parent);
        }
        var ds = new DriverManagerDataSource();
        ds.setDriverClassName("org.sqlite.JDBC");
        ds.setUrl("jdbc:sqlite:" + db.toAbsolutePath());
        runSchema(ds);
        return ds;
    }

    private static void runSchema(DataSource ds) throws Exception {
        try (var conn = ds.getConnection(); var st = conn.createStatement()) {
            var res = new ClassPathResource("schema.sql");
            String sql = StreamUtils.copyToString(res.getInputStream(), StandardCharsets.UTF_8);
            for (String part : sql.split(";")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    st.execute(trimmed);
                }
            }
        }
    }

    @Bean
    public JdbcTemplate jdbcTemplate(DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }
}
