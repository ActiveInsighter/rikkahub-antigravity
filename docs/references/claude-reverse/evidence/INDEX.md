# REA 证据索引

> 由 `rea-agents 7.2.0`（jadx-headless-mcp 0.8.0）对 `claude.apk`（1.261124.19，SHA-256 `a4b543e6c137dd599dfc512fde9642fdac0c47906c764420c59fe803a06b2a75`）生成。
> 每个 `*.bundle.json` 是 REA 的规范 Evidence bundle（可用 `rea evidence-import` 导入）；`representation=smali` 表示 JADX 反编译失败、REA 自动回退到带注释的 smali。

## 方法级证据（`m_*.bundle.json`）

| 文件 | evidence_id | 表示 | 目标方法 | 签名 |
|---|---|---|---|---|
| `m_d48_b63_B.bundle.json` | `ev_c8db779183eae75d3242e0b407411aaca113b890545d1280220e0448f539c522` | java | `d48.b63#B` | `B(java.util.List, java.lang.String, p01.d, boolean, j5.v, boolean, boolean, h8.bf, int): void` |
| `m_d48_b94_C.bundle.json` | `ev_c1143f6ab18b3b9a87d3f8fbdd8cd7d30976163a757c6d9c9b2601443617da37` | java | `d48.b94#C` | `C(java.util.List, java.lang.String, h8.bf): d48.mz` |
| `m_d48_bb8_B.bundle.json` | `ev_c2ddc72f4e734082a52480b634c21a479252730ef5114e7ab4d0edfa0bc5dbe1` | java | `d48.bb8#B` | `B(java.util.List, java.lang.String, d48.nc, j5.v, d48.bc0, boolean, boolean, h8.bf, int, int): void` |
| `m_d48_j0_J.bundle.json` | `ev_ac8a31a28117b4511d4eda95cc8c9246c5601eec8303b002f9f920c2e3468bd2` | java | `d48.j0#J` | `J(d48.bb2, boolean, java.lang.String, h8.bf, int): void` |
| `m_d48_rc_invoke.bundle.json` | `ev_f23eb46a6e82b3d603770cf23c10ef232c151af622b34e27390092f5c20b8eaa` | smali | `d48.rc#invoke` | `invoke(): java.lang.Object` |
| `m_d93_bf4_invoke.bundle.json` | `ev_96783b080c8eff3bccecfa9cfd26b8cc961d434f00b2d5521fdb7f10248bc564` | smali | `d93.bf4#invoke` | `invoke(java.lang.Object): java.lang.Object` |
| `m_f88_f_B.bundle.json` | `ev_169c6f04bc3801ff6f8e6d9074ccf57e4b9298fa90df193992a0e9689ef4dc92` | java | `f88.f#B` | `B(k78.b4, k79.b, h8.bf, int): j5.v` |
| `m_k02_j_C.bundle.json` | `ev_cba7bd5edcb3329951267c33472b11733a44a81491dd299a0876f3788ff52cc4` | java | `k02.j#C` | `C(java.util.List, p01.j, h8.bf): d4.d6` |
| `m_k41_b5_F.bundle.json` | `ev_33d02360f023d5804a445b3e873b4e40f8e77e011fe87ab977633890660ca747` | java | `k41.b5#F` | `F(k41.ck, e33.c0): k41.q` |
| `m_k78_r_G.bundle.json` | `ev_721beeabf97541dbccd68388a3248f5644fd5a73dc8bda65e0b4ee1990a2a1f7` | java | `k78.r#G` | `G(k86.b, k86.b): java.util.LinkedHashMap` |
| `m_k80_j_F.bundle.json` | `ev_289ea712eb6fb51f9b545efb7e372c26f7e417ace298aa98ece4eb73aeec8927` | java | `k80.j#F` | `F(k89.f, o90.f): java.lang.Object` |
| `m_k80_p_C.bundle.json` | `ev_522712467dd2cafa9a5b83e77513c070d985a998603bd475d11cddff83b9757f` | java | `k80.p#C` | `C(o90.f): java.lang.Object` |
| `m_n30_b2_X.bundle.json` | `ev_93e2b9b66930b64aaee315939c7a8a8b96712a210d151aff49ba75835c0664c1` | java | `n30.b2#X` | `X(k41.ck, k41.d8, e33.c0): k41.f5` |

## 类级证据（`cls_*.bundle.json`）

| 文件 | evidence_id | 类 | 方法数 | 字段数 |
|---|---|---|---|---|
| `cls_d48_b94.bundle.json` | `ev_7b05209d5e4db3ed001dab453e866156cb607b5989b88393ce23709cbec3bbb0` | `d48.b94` | 3 | 1 |
| `cls_d48_bb2.bundle.json` | `ev_1a30af63ec7f5c99eb4d3b9d7e662b1e1106e8644b519e03dce75571e93d9811` | `d48.bb2` | 2 | 10 |
| `cls_d48_bb3.bundle.json` | `ev_6045d986945423d2577a181bd7c3b4917f36350071c530afd0749b1bbbbde541` | `d48.bb3` | 2 | 3 |
| `cls_f88_f.bundle.json` | `ev_85b67060434a4178750031b07bbd174c78dc0596cf57a729a763113ca2c4744e` | `f88.f` | 3 | 3 |
| `cls_f88_k.bundle.json` | `ev_297067645096e1792bab815448c95cbe0fc2648f65dd04d3d42d2e95f0790dd8` | `f88.k` | 2 | 7 |
| `cls_f88_l.bundle.json` | `ev_3aa647829bd784d5e0850d4e1f22621612e1ca1d1de498d0a559418d150ffda6` | `f88.l` | 4 | 8 |
| `cls_k41_ck.bundle.json` | `ev_2c2576a027fd76b55464df09cdeabfc0b2884df0e4d51a132f8ffd10d78d4f41` | `k41.ck` | 26 | 12 |
| `cls_k41_d8.bundle.json` | `ev_f65be345eb181a406d8dc8dd163eb6bf32ec8a8cba9fcd2f0ee85281c6770c38` | `k41.d8` | 3 | 6 |
| `cls_k80_j.bundle.json` | `ev_1ceb237e2b750293369a6faedc2dd722804b05879026ae8c1cf8f592385633b4` | `k80.j` | 8 | 7 |
| `cls_k80_p.bundle.json` | `ev_5412e78e58267cb44479d09af6682499ae47a72a1fce4eb9e889b72100aa35c5` | `k80.p` | 11 | 9 |
| `cls_k89_f.bundle.json` | `ev_d59ce0b78c8c22cd026e5d4b9d8f594af3945ca78f3b3e8bc6b43d1843ccc39f` | `k89.f` | 6 | 4 |

> 生成时间：2026-12-22；方法采集耗时约 50~60 s/个（每次重新加载 APK ~50 s）。

