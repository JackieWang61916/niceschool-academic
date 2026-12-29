package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.core.io.support.EncodedResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

/** Keep the published v1 installer as the single baseline for fresh databases. */
public final class V1__NiceSchool extends BaseJavaMigration {
    private final ClassPathResource sql = new ClassPathResource("db/base/school.sql");

    @Override
    public Integer getChecksum() {
        try {
            CRC32 crc = new CRC32();
            crc.update(sql.getContentAsString(StandardCharsets.UTF_8).replace("\r\n", "\n")
                    .getBytes(StandardCharsets.UTF_8));
            return (int) crc.getValue();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    public void migrate(Context context) {
        ScriptUtils.executeSqlScript(context.getConnection(), new EncodedResource(sql, StandardCharsets.UTF_8));
    }
}
