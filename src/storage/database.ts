/**
 * SQLite 数据库封装（文档第 6 节）
 *
 * 基于 better-sqlite3，提供 schema 初始化与基本访问。
 * 支持 :memory: 与文件路径。
 */
import Database from 'better-sqlite3';
import type { Database as DB, Statement } from 'better-sqlite3';
import { SCHEMA_SQL, SCHEMA_VERSION } from './schema.js';

export class MeshDatabase {
  readonly db: DB;

  constructor(path: string | ':memory:' = ':memory:') {
    this.db = new Database(path);
    this.db.pragma('journal_mode = WAL');
    this.db.pragma('foreign_keys = ON');
  }

  /** 初始化 schema */
  init(): void {
    this.db.exec(SCHEMA_SQL);
    this.db.pragma(`user_version = ${SCHEMA_VERSION}`);
  }

  /** 当前 schema 版本 */
  version(): number {
    const row = this.db.pragma('user_version', { simple: true }) as number;
    return row;
  }

  prepare(sql: string): Statement {
    return this.db.prepare(sql);
  }

  transaction<T>(fn: () => T): T {
    return this.db.transaction(fn)();
  }

  close(): void {
    this.db.close();
  }
}
