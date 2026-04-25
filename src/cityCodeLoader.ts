import * as XLSX from 'xlsx';
import { fileURLToPath } from 'url';
import { dirname, join } from 'path';

const __filename = fileURLToPath(import.meta.url);
const __dirname = dirname(__filename);

export class CityCodeLoader {
  private cityToAdcode: Map<string, string> = new Map();

  constructor() {
    this.loadCityCodeMapping();
  }

  private loadCityCodeMapping(): void {
    try {
      const excelPath = join(__dirname, '../resources/AMap_adcode_citycode.xlsx');
      const workbook = XLSX.readFile(excelPath);
      const sheetName = workbook.SheetNames[0];
      const sheet = workbook.Sheets[sheetName];
      const data = XLSX.utils.sheet_to_json<{ [key: string]: any }>(sheet, { header: 1 });

      for (let i = 1; i < data.length; i++) {
        const row = data[i] as any[];
        const chineseName = String(row[0] || '').trim();
        const adcode = String(row[1] || '').trim();

        if (chineseName && adcode) {
          this.cityToAdcode.set(chineseName, adcode);

          if (chineseName.endsWith('市') || chineseName.endsWith('区')) {
            const shortName = chineseName.substring(0, chineseName.length - 1);
            this.cityToAdcode.set(shortName, adcode);
          }
        }
      }

      console.error(`[INFO] 加载城市编码完成，共 ${this.cityToAdcode.size} 条映射`);
    } catch (error) {
      console.error(`[ERROR] 加载城市编码失败：${error}`);
    }
  }

  public getAdcode(city: string): string | null {
    let adcode = this.cityToAdcode.get(city);

    if (!adcode) {
      for (const [key, value] of this.cityToAdcode.entries()) {
        if (key.includes(city) || city.includes(key)) {
          adcode = value;
          break;
        }
      }
    }

    return adcode || null;
  }
}
