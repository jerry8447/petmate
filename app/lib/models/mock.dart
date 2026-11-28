/// 降级兜底数据（11 可降级：第三方/服务端故障时静态兜底，数据与原型一致）
library mock;

import '../models/models.dart';
import '../models/eco_models.dart';

final mockPets = [
  Pet(
    id: 'p-001', species: '猫', breed: '布偶猫', nickname: '糖糖', gender: '母',
    ageText: '2岁', weight: 4.1, sterilized: true, completeness: 0.85, avatarAsset: 'avatar_cat',
    vaccines: [VaccineRecord(name: '猫三联（年度加强）', date: '2026-12-01', org: '安安宠物医院'),
               VaccineRecord(name: '体外驱虫', date: '2026-11-20', org: '家')],
    weights: [WeightLog(weight: 3.9, loggedAt: '2026-09-01'), WeightLog(weight: 4.0, loggedAt: '2026-10-01'),
              WeightLog(weight: 4.1, loggedAt: '2026-11-01')],
  ),
  Pet(
    id: 'p-002', species: '犬', breed: '金毛寻回犬', nickname: '豆豆', gender: '公',
    ageText: '3岁', weight: 28.5, sterilized: true, completeness: 0.60, avatarAsset: 'pet_2',
    weights: [WeightLog(weight: 28.5, loggedAt: '2026-11-01')],
  ),
];

final mockReminders = [
  Reminder(id: 'r-1', petId: 'p-001', type: 'vaccine', title: '猫三联年度加强', planDate: '2026-12-01', status: 'pending'),
  Reminder(id: 'r-2', petId: 'p-001', type: 'deworm', title: '体外驱虫（大宠爱）', planDate: '2026-11-20', status: 'pending'),
  Reminder(id: 'r-3', petId: 'p-001', type: 'checkup', title: '常规体检', planDate: '2027-01-15', status: 'pending'),
  Reminder(id: 'r-4', petId: 'p-001', type: 'groom', title: '洗护美容', planDate: '2026-12-10', status: 'pending'),
  Reminder(id: 'r-5', petId: 'p-002', type: 'vaccine', title: '犬四联加强', planDate: '2026-12-15', status: 'pending'),
];

final mockCheckins = [
  Checkin(id: 'c-1', date: '2026-11-24', appetite: '正常', spirit: '活泼', stool: '正常', walkDone: true),
  Checkin(id: 'c-2', date: '2026-11-25', appetite: '下降', spirit: '一般', stool: '偏软', walkDone: false),
  Checkin(id: 'c-3', date: '2026-11-26', appetite: '下降', spirit: '萎靡', stool: '偏软', walkDone: false),
];

final mockProducts = [
  Product(id: 'g-1', title: '低敏无谷全价猫粮 1.5kg', subtitle: '低敏无谷全价猫粮 1.5kg',
      spec: '鸡肉配方 · 益生菌 · 无谷', priceLow: 128, priceHigh: 138, badge: '匹配敏感肤质',
      imageAsset: 'prod_food', reason: '布偶猫 · 皮肤敏感标签匹配', tags: ['主粮', '布偶猫']),
  Product(id: 'g-2', title: '宠物专用洗耳液 120ml', subtitle: '宠物专用洗耳液 120ml',
      spec: '温和清洁 · 除味止痒', priceLow: 45, priceHigh: 55, badge: '口碑好评',
      imageAsset: 'prod_ear', reason: '匹配耳道症状', tags: ['洗护', '耳道']),
  Product(id: 'g-3', title: '体外驱虫滴剂 3支装', subtitle: '体外驱虫滴剂 3支装',
      spec: '外用 · 按月定期', priceLow: 89, priceHigh: 99, badge: '驱虫必备',
      imageAsset: 'prod_deworm', reason: '提醒联动', tags: ['洗护', '驱虫']),
  Product(id: 'g-4', title: '冻干猫零食 50g', subtitle: '冻干猫零食 50g',
      spec: '单一蛋白 · 复水喂养', priceLow: 39, priceHigh: 45, badge: '补充营养',
      imageAsset: 'prod_snack', reason: '成猫低敏零食', tags: ['零食', '成猫']),
];

final mockStores = [
  Store(id: 's-1', name: '安安宠物医院', category: '宠物医院', rating: 4.9, distanceKm: 2.5,
      packageName: '耳道检查套餐', priceFrom: 128, licenseVerified: true, imageAsset: 'store_1'),
  Store(id: 's-2', name: '萌宠堂洗护美容', category: '洗护美容', rating: 4.7, distanceKm: 1.2,
      packageName: '精致洗护套餐 · 含SPA', priceFrom: 88, licenseVerified: true, imageAsset: 'store_2'),
  Store(id: 's-3', name: '宠爱动物诊疗中心', category: '宠物医院', rating: 4.8, distanceKm: 3.6,
      packageName: '常规体检套餐', priceFrom: 199, licenseVerified: true, imageAsset: 'store_3'),
];

final mockContents = [
  ContentItem(id: 'c-1', title: '布偶猫耳螨护理实录，7天好转全过程', badge: '经验分享',
      author: '糖妈日记', likes: 1200, tags: ['布偶猫', '耳道护理'], imageAsset: 'content_1'),
  ContentItem(id: 'c-2', title: '猫咪频繁甩头怎么办？我踩过的坑', badge: '经验分享',
      author: '阿布妈妈', likes: 986, tags: ['症状护理', '耳道'], imageAsset: 'content_2'),
  ContentItem(id: 'c-3', title: '新手养猫疫苗时间表（收藏版）', badge: '经验分享',
      author: '小满同学', likes: 2300, tags: ['幼猫', '疫苗'], imageAsset: 'content_3'),
  ContentItem(id: 'c-4', title: '换粮软便？7天渐进换粮法', badge: '经验分享',
      author: '布丁爸比', likes: 765, tags: ['科学喂养', '肠胃'], imageAsset: 'content_4'),
];
  
