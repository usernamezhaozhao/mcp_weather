package com.qi.mcp_weather.mcp;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.apache.poi.ss.usermodel.*;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.util.HashMap;
import java.util.Map;

/**
 * MCP 服务器 - 天气查询工具
 * 实现 JSON-RPC 2.0 over stdio，提供 tools/list 和 tools/call 方法
 */
public class WeatherMcpServer {

    // 高德地图 API Key（请替换为你自己的有效 key）
    private static final String AMAP_KEY = "2d866721e3ee378cbd3124b735c4c3fc";

    // 城市名 -> adcode 映射表
    private static final Map<String, String> CITY_TO_ADCODE = new HashMap<>();

    private static final Gson gson = new Gson();
    private static final OkHttpClient httpClient = new OkHttpClient();

    static {
        loadCityCodeMapping();
    }

    /**
     * 从 Excel 文件加载城市编码映射
     */
    private static void loadCityCodeMapping() {
        try (InputStream is = WeatherMcpServer.class.getResourceAsStream("/AMap_adcode_citycode.xlsx")) {
            Workbook workbook = WorkbookFactory.create(is);
            Sheet sheet = workbook.getSheetAt(0);
            for (Row row : sheet) {
                if (row.getRowNum() == 0) continue; // 跳过标题行
                String chineseName = getCellString(row.getCell(0));
                String adcode = getCellString(row.getCell(1));
                if (chineseName != null && !chineseName.isEmpty() && adcode != null && !adcode.isEmpty()) {
                    CITY_TO_ADCODE.put(chineseName, adcode);
                    // 添加无“市”“区”后缀的简称
                    if (chineseName.endsWith("市") || chineseName.endsWith("区")) {
                        CITY_TO_ADCODE.put(chineseName.substring(0, chineseName.length() - 1), adcode);
                    }
                }
            }
            System.err.println("[INFO] 加载城市编码完成，共 " + CITY_TO_ADCODE.size() + " 条映射");
        } catch (Exception e) {
            System.err.println("[ERROR] 加载城市编码失败：" + e.getMessage());
        }
    }

    private static String getCellString(Cell cell) {
        if (cell == null) return null;
        cell.setCellType(CellType.STRING);
        return cell.getStringCellValue().trim();
    }

    /**
     * 温度单位枚举（用于内部转换）
     */
    public enum TemperatureUnit {
        CELSIUS, FAHRENHEIT
    }

    /**
     * 核心天气查询逻辑（完全来自你的 WeatherTools）
     */
    private static String queryWeather(String city, TemperatureUnit unit) {
        // 1. 找 adcode
        String adcode = CITY_TO_ADCODE.get(city);
        if (adcode == null) {
            // 模糊匹配
            for (Map.Entry<String, String> entry : CITY_TO_ADCODE.entrySet()) {
                if (entry.getKey().contains(city) || city.contains(entry.getKey())) {
                    adcode = entry.getValue();
                    break;
                }
            }
        }
        if (adcode == null) {
            return "未找到城市：" + city;
        }

        // 2. 调用高德 API
        String url = "https://restapi.amap.com/v3/weather/weatherInfo?key=" + AMAP_KEY
                + "&city=" + adcode
                + "&extensions=base"
                + "&output=JSON";

        Request request = new Request.Builder().url(url).get().build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                return "天气服务请求失败，HTTP状态码：" + response.code();
            }
            String body = response.body().string();
            JsonObject json = JsonParser.parseString(body).getAsJsonObject();
            if (!"1".equals(json.get("status").getAsString())) {
                return "天气接口返回错误：" + json.get("info").getAsString();
            }

            JsonObject live = json.getAsJsonArray("lives").get(0).getAsJsonObject();
            String province = live.get("province").getAsString();
            String cityName = live.get("city").getAsString();
            String weather = live.get("weather").getAsString();
            double celsius = Double.parseDouble(live.get("temperature").getAsString());
            String windDirection = live.get("winddirection").getAsString();
            String windPower = live.get("windpower").getAsString();
            String humidity = live.get("humidity").getAsString();

            if (unit == TemperatureUnit.FAHRENHEIT) {
                double fahrenheit = celsius * 9.0 / 5.0 + 32;
                return String.format("%s%s，天气：%s，温度：%.1f℉，风向：%s，风力：%s级，湿度：%s%%",
                        province, cityName, weather, fahrenheit, windDirection, windPower, humidity);
            } else {
                return String.format("%s%s，天气：%s，温度：%.1f℃，风向：%s，风力：%s级，湿度：%s%%",
                        province, cityName, weather, celsius, windDirection, windPower, humidity);
            }
        } catch (Exception e) {
            return "获取天气时发生异常：" + e.getMessage();
        }
    }

    // ==================== MCP JSON-RPC 处理逻辑 ====================

    public static void main(String[] args) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
        PrintWriter writer = new PrintWriter(System.out, true);
        String line;

        while ((line = reader.readLine()) != null) {
            if (line.isBlank()) continue;
            try {
                JsonObject req = JsonParser.parseString(line).getAsJsonObject();
                String method = req.get("method").getAsString();
                String id = req.has("id") ? req.get("id").getAsString() : null;
                JsonObject params = req.has("params") ? req.get("params").getAsJsonObject() : null;

                JsonObject response = null;
                switch (method) {
                    case "initialize":
                        response = handleInitialize(id);
                        break;
                    case "tools/list":
                        response = handleListTools(id);
                        break;
                    case "tools/call":
                        response = handleCallTool(id, params);
                        break;
                    default:
                        response = errorResponse(id, -32601, "Method not found");
                }
                if (response != null) {
                    writer.println(gson.toJson(response));
                }
            } catch (Exception e) {
                JsonObject err = new JsonObject();
                err.addProperty("jsonrpc", "2.0");
                err.add("error", createErrorObject(-32700, "Parse error", null));
                writer.println(gson.toJson(err));
            }
        }
    }

    private static JsonObject handleInitialize(String id) {
        JsonObject response = new JsonObject();
        response.addProperty("jsonrpc", "2.0");
        response.addProperty("id", id);
        JsonObject result = new JsonObject();
        result.addProperty("protocolVersion", "0.1.0");
        JsonObject capabilities = new JsonObject();
        JsonObject toolsCap = new JsonObject();
        toolsCap.addProperty("listChanged", false);
        capabilities.add("tools", toolsCap);
        result.add("capabilities", capabilities);
        JsonObject serverInfo = new JsonObject();
        serverInfo.addProperty("name", "weather-mcp-server");
        serverInfo.addProperty("version", "1.0.0");
        result.add("serverInfo", serverInfo);
        response.add("result", result);
        return response;
    }

    private static JsonObject handleListTools(String id) {
        JsonObject response = new JsonObject();
        response.addProperty("jsonrpc", "2.0");
        response.addProperty("id", id);
        JsonArray tools = new JsonArray();
        JsonObject tool = new JsonObject();
        tool.addProperty("name", "get_weather");
        tool.addProperty("description", "获取指定城市的实时天气信息，支持摄氏度和华氏度");
        JsonObject inputSchema = new JsonObject();
        inputSchema.addProperty("type", "object");
        JsonObject properties = new JsonObject();

        JsonObject cityProp = new JsonObject();
        cityProp.addProperty("type", "string");
        cityProp.addProperty("description", "城市名称，例如：济南、北京、上海");
        properties.add("city", cityProp);

        JsonObject unitProp = new JsonObject();
        unitProp.addProperty("type", "string");
        unitProp.addProperty("enum", "CELSIUS,FAHRENHEIT");
        unitProp.addProperty("description", "温度单位：CELSIUS（摄氏度）或 FAHRENHEIT（华氏度）");
        properties.add("temperatureUnit", unitProp);

        inputSchema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("city");
        required.add("temperatureUnit");
        inputSchema.add("required", required);
        tool.add("inputSchema", inputSchema);
        tools.add(tool);
        response.add("result", tools);
        return response;
    }

    private static JsonObject handleCallTool(String id, JsonObject params) {
        String toolName = params.get("name").getAsString();
        if (!"get_weather".equals(toolName)) {
            return errorResponse(id, -32601, "Tool not found: " + toolName);
        }
        JsonObject arguments = params.getAsJsonObject("arguments");
        String city = arguments.get("city").getAsString();
        String unitStr = arguments.get("temperatureUnit").getAsString();
        TemperatureUnit unit;
        try {
            unit = TemperatureUnit.valueOf(unitStr);
        } catch (IllegalArgumentException e) {
            return errorResponse(id, -32602, "Invalid temperatureUnit: " + unitStr + ". Must be CELSIUS or FAHRENHEIT");
        }

        String weatherResult = queryWeather(city, unit);

        JsonObject response = new JsonObject();
        response.addProperty("jsonrpc", "2.0");
        response.addProperty("id", id);
        JsonObject result = new JsonObject();
        JsonArray content = new JsonArray();
        JsonObject textContent = new JsonObject();
        textContent.addProperty("type", "text");
        textContent.addProperty("text", weatherResult);
        content.add(textContent);
        result.add("content", content);
        response.add("result", result);
        return response;
    }

    private static JsonObject errorResponse(String id, int code, String message) {
        JsonObject err = new JsonObject();
        err.addProperty("jsonrpc", "2.0");
        err.addProperty("id", id);
        err.add("error", createErrorObject(code, message, null));
        return err;
    }

    private static JsonObject createErrorObject(int code, String message, Object data) {
        JsonObject error = new JsonObject();
        error.addProperty("code", code);
        error.addProperty("message", message);
        if (data != null) error.addProperty("data", data.toString());
        return error;
    }
}