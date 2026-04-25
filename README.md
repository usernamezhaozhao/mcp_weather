# MCP Weather Server

一个基于高德地图 API 的天气查询 MCP 服务器，支持通过 Model Context Protocol 获取中国城市的实时天气信息。

## 功能特性

- 🌤️ 实时天气查询
- 🌡️ 支持摄氏度和华氏度
- 🗺️ 覆盖中国所有城市
- 🔌 标准 MCP 协议接口

## 安装

```bash
npm install -g @nick7924510743/mcp-weather
```

或使用 npx 直接运行：

```bash
npx @nick7924510743/mcp-weather
```

## 配置

在 Claude Desktop 或其他 MCP 客户端的配置文件中添加：

```json
{
  "mcpServers": {
    "weather": {
      "command": "npx",
      "args": ["@nick7924510743/mcp-weather"]
    }
  }
}
```

## 使用方法

服务器提供一个工具：

### get_weather

获取指定城市的实时天气信息。

**参数：**
- `city` (string, 必需): 城市名称，例如：济南、北京、上海
- `temperatureUnit` (string, 必需): 温度单位，可选值：
  - `CELSIUS`: 摄氏度
  - `FAHRENHEIT`: 华氏度

**示例：**

```json
{
  "city": "北京",
  "temperatureUnit": "CELSIUS"
}
```

**返回示例：**

```
北京市北京，天气：晴，温度：25.0℃，风向：南，风力：3级，湿度：45%
```

## 开发

```bash
# 克隆仓库
git clone https://github.com/nick7924510743/mcp-weather.git
cd mcp-weather

# 安装依赖
npm install

# 开发模式运行
npm run dev

# 构建
npm run build
```

## 许可证

MIT

## 作者

nick7924510743
