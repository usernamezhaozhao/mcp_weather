#!/usr/bin/env node

import { Server } from '@modelcontextprotocol/sdk/server/index.js';
import { StdioServerTransport } from '@modelcontextprotocol/sdk/server/stdio.js';
import {
  CallToolRequestSchema,
  ListToolsRequestSchema,
} from '@modelcontextprotocol/sdk/types.js';
import axios from 'axios';
import { CityCodeLoader } from './cityCodeLoader.js';

const AMAP_KEY = '2d866721e3ee378cbd3124b735c4c3fc';

enum TemperatureUnit {
  CELSIUS = 'CELSIUS',
  FAHRENHEIT = 'FAHRENHEIT',
}

class WeatherMcpServer {
  private server: Server;
  private cityCodeLoader: CityCodeLoader;

  constructor() {
    this.cityCodeLoader = new CityCodeLoader();
    this.server = new Server(
      {
        name: 'weather-mcp-server',
        version: '1.0.0',
      },
      {
        capabilities: {
          tools: {},
        },
      }
    );

    this.setupHandlers();
  }

  private setupHandlers(): void {
    this.server.setRequestHandler(ListToolsRequestSchema, async () => ({
      tools: [
        {
          name: 'get_weather',
          description: '获取指定城市的实时天气信息，支持摄氏度和华氏度',
          inputSchema: {
            type: 'object',
            properties: {
              city: {
                type: 'string',
                description: '城市名称，例如：济南、北京、上海',
              },
              temperatureUnit: {
                type: 'string',
                enum: ['CELSIUS', 'FAHRENHEIT'],
                description: '温度单位：CELSIUS（摄氏度）或 FAHRENHEIT（华氏度）',
              },
            },
            required: ['city', 'temperatureUnit'],
          },
        },
      ],
    }));

    this.server.setRequestHandler(CallToolRequestSchema, async (request) => {
      if (request.params.name !== 'get_weather') {
        throw new Error(`Unknown tool: ${request.params.name}`);
      }

      const { city, temperatureUnit } = request.params.arguments as {
        city: string;
        temperatureUnit: string;
      };

      if (!Object.values(TemperatureUnit).includes(temperatureUnit as TemperatureUnit)) {
        throw new Error(
          `Invalid temperatureUnit: ${temperatureUnit}. Must be CELSIUS or FAHRENHEIT`
        );
      }

      const weatherResult = await this.queryWeather(
        city,
        temperatureUnit as TemperatureUnit
      );

      return {
        content: [
          {
            type: 'text',
            text: weatherResult,
          },
        ],
      };
    });
  }

  private async queryWeather(
    city: string,
    unit: TemperatureUnit
  ): Promise<string> {
    const adcode = this.cityCodeLoader.getAdcode(city);

    if (!adcode) {
      return `未找到城市：${city}`;
    }

    const url = `https://restapi.amap.com/v3/weather/weatherInfo`;
    const params = {
      key: AMAP_KEY,
      city: adcode,
      extensions: 'base',
      output: 'JSON',
    };

    try {
      const response = await axios.get(url, { params });
      const data = response.data;

      if (data.status !== '1') {
        return `天气接口返回错误：${data.info}`;
      }

      const live = data.lives[0];
      const province = live.province;
      const cityName = live.city;
      const weather = live.weather;
      const celsius = parseFloat(live.temperature);
      const windDirection = live.winddirection;
      const windPower = live.windpower;
      const humidity = live.humidity;

      if (unit === TemperatureUnit.FAHRENHEIT) {
        const fahrenheit = (celsius * 9.0) / 5.0 + 32;
        return `${province}${cityName}，天气：${weather}，温度：${fahrenheit.toFixed(
          1
        )}℉，风向：${windDirection}，风力：${windPower}级，湿度：${humidity}%`;
      } else {
        return `${province}${cityName}，天气：${weather}，温度：${celsius.toFixed(
          1
        )}℃，风向：${windDirection}，风力：${windPower}级，湿度：${humidity}%`;
      }
    } catch (error) {
      return `获取天气时发生异常：${error}`;
    }
  }

  async run(): Promise<void> {
    const transport = new StdioServerTransport();
    await this.server.connect(transport);
    console.error('Weather MCP server running on stdio');
  }
}

const server = new WeatherMcpServer();
server.run().catch(console.error);
