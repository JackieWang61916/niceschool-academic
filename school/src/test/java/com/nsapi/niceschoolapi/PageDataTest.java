package com.nsapi.niceschoolapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.pagehelper.Page;
import com.nsapi.niceschoolapi.common.base.PageData;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PageDataTest {
    @Test
    public void returnsCurrentRowsAndTheFullLongTotalInLayuiJson() throws Exception {
        Page<String> rows = new Page<>(300_000_001, 10);
        rows.add("last row");
        rows.setTotal(3_000_000_001L);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode json = mapper.valueToTree(PageData.fromRows(rows));
        assertEquals(mapper.readTree("{\"code\":0,\"msg\":\"\",\"count\":3000000001,\"data\":[\"last row\"]}"), json);
    }
}
