import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Alert,
  Badge,
  Button,
  Card,
  Drawer,
  EmptyState,
  Field,
  inputClass,
  Modal,
  PageHeader,
  Toast,
  useToast,
} from '../../components/ui';
import { feeService } from '../../services/feeService';
import { apartmentService } from '../../services/apartmentService';
import { authService } from '../../services/authService';

const formatCurrency = (val) => {
  if (val === null || val === undefined || val === '') return '0 ₫';
  const num = Number(val);
  if (Number.isNaN(num)) return String(val);
  return new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(num);
};

const formatNumber = (val) => {
  if (val === null || val === undefined || val === '') return '0';
  const num = Number(val);
  if (Number.isNaN(num)) return String(val);
  return new Intl.NumberFormat('vi-VN').format(num);
};

const formatDate = (dateStr) => {
  if (!dateStr) return '—';
  const parts = String(dateStr).slice(0, 10).split('-');
  if (parts.length === 3) {
    return `${parts[2]}/${parts[1]}/${parts[0]}`;
  }
  return dateStr;
};

const campaignStatusLabel = (status) => {
  switch (status) {
    case 'ACTIVE':
      return 'Đang hoạt động';
    case 'DRAFT':
      return 'Mới tạo';
    case 'CLOSED':
      return 'Hoàn thành';
    case 'CANCELLED':
      return 'Hủy bỏ';
    default:
      return status || '—';
  }
};

const obligationStatusLabel = (status) => {
  switch (status) {
    case 'PAID':
      return 'Đã nộp';
    case 'OVERDUE':
      return 'Quá hạn';
    case 'CANCELLED':
      return 'Hủy bỏ';
    case 'UNPAID':
    default:
      return 'Chờ nộp';
  }
};

const getCurrentYearMonth = () => {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, '0');
  return `${y}-${m}`;
};

const getDefaultDatesForPeriod = (period) => {
  const match = /^(\d{4})-(\d{2})$/.exec(period || '');
  if (!match) {
    const today = new Date().toISOString().slice(0, 10);
    return { start: today, end: today };
  }
  const year = Number(match[1]);
  const month = Number(match[2]);
  const lastDay = new Date(year, month, 0).getDate();
  return {
    start: `${match[1]}-${match[2]}-01`,
    end: `${match[1]}-${match[2]}-${String(lastDay).padStart(2, '0')}`,
  };
};

/**
 * Trang Quản lý khoản thu & Đóng góp tự nguyện (Thành viên 3 - Long - F05 - Task L1).
 * Đã nối toàn bộ API F05, loại bỏ hoàn toàn dữ liệu mock, hỗ trợ phân quyền BQT / NV / RESIDENT.
 */
export function FeesPage() {
  const role = authService.getUserRole();
  const isBqt = role === 'BQT';
  const isStaff = role === 'BQT' || role === 'NV';

  const [activeTab, setActiveTab] = useState('campaigns'); // 'campaigns' | 'donations' | 'create'
  const { message, show } = useToast();

  // --- Danh mục dùng chung (Loại phí & căn hộ đang hoạt động) ---
  const [feeTypes, setFeeTypes] = useState([]);
  const [activeApartments, setActiveApartments] = useState([]);

  // --- Tab 1: Đợt thu phí bắt buộc ---
  const [campaigns, setCampaigns] = useState([]);
  const [campaignsLoading, setCampaignsLoading] = useState(false);
  const [campaignsError, setCampaignsError] = useState('');
  const [filterPeriod, setFilterPeriod] = useState('');
  const [filterFeeTypeId, setFilterFeeTypeId] = useState('');
  const [filterCampaignStatus, setFilterCampaignStatus] = useState('');

  // --- Tab 2: Chiến dịch đóng góp tự nguyện ---
  const [donations, setDonations] = useState([]);
  const [donationsLoading, setDonationsLoading] = useState(false);
  const [donationsError, setDonationsError] = useState('');
  const [filterDonationStatus, setFilterDonationStatus] = useState('');

  // --- Drawer chi tiết đợt thu & danh sách nghĩa vụ ---
  const [detailCampaign, setDetailCampaign] = useState(null);
  const [detailObligations, setDetailObligations] = useState([]);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');

  // --- Modal sửa thông tin đợt thu bắt buộc (PATCH /fee-campaigns/{id}) ---
  const [editingCampaign, setEditingCampaign] = useState(null);
  const [editCampaignName, setEditCampaignName] = useState('');
  const [editCampaignDueDate, setEditCampaignDueDate] = useState('');
  const [editCampaignDesc, setEditCampaignDesc] = useState('');
  const [editSubmitting, setEditSubmitting] = useState(false);
  const [editError, setEditError] = useState('');

  // --- Modal cập nhật đơn giá mặc định loại phí (chỉ BQT) ---
  const [priceModalOpen, setPriceModalOpen] = useState(false);
  const [priceFeeTypeId, setPriceFeeTypeId] = useState('');
  const [priceValue, setPriceValue] = useState('');
  const [priceSubmitting, setPriceSubmitting] = useState(false);
  const [priceError, setPriceError] = useState('');

  // --- Modal xác nhận thao tác vòng đời (hủy đợt thu, kích hoạt / đóng / hủy đóng góp) ---
  const [confirmAction, setConfirmAction] = useState(null);
  // confirmAction: { type: 'CANCEL_FEE' | 'ACTIVATE_DONATION' | 'CLOSE_DONATION' | 'CANCEL_DONATION', item, title, description, danger }
  const [actionSubmitting, setActionSubmitting] = useState(false);
  const [actionError, setActionError] = useState('');

  // --- Tab 3: Form tạo đợt thu / chiến dịch đóng góp ---
  const initialPeriod = getCurrentYearMonth();
  const initialDates = getDefaultDatesForPeriod(initialPeriod);
  const [isVoluntaryMode, setIsVoluntaryMode] = useState(false);

  // Form phí bắt buộc
  const [selectedFeeTypeId, setSelectedFeeTypeId] = useState('');
  const [campaignName, setCampaignName] = useState('');
  const [feePeriod, setFeePeriod] = useState(initialPeriod);
  const [collectionStartDate, setCollectionStartDate] = useState(initialDates.start);
  const [dueDate, setDueDate] = useState(initialDates.end);
  const [customUnitPrice, setCustomUnitPrice] = useState('');
  const [description, setDescription] = useState('');
  const [targetMode, setTargetMode] = useState('ALL_ACTIVE'); // 'ALL_ACTIVE' | 'ONE_APARTMENT'
  const [targetApartmentId, setTargetApartmentId] = useState('');

  const [previewData, setPreviewData] = useState(null);
  const [previewLoading, setPreviewLoading] = useState(false);
  const [createError, setCreateError] = useState('');
  const [confirmCreateOpen, setConfirmCreateOpen] = useState(false);
  const [createSubmitting, setCreateSubmitting] = useState(false);

  // Form đóng góp tự nguyện
  const [donationName, setDonationName] = useState('');
  const [donationStartDate, setDonationStartDate] = useState(initialDates.start);
  const [donationEndDate, setDonationEndDate] = useState(initialDates.end);
  const [donationTargetAmount, setDonationTargetAmount] = useState('');
  const [donationDescription, setDonationDescription] = useState('');

  const selectedFeeType = useMemo(
    () => feeTypes.find((ft) => String(ft.id) === String(selectedFeeTypeId)) || null,
    [feeTypes, selectedFeeTypeId]
  );

  // --- Tải danh mục loại phí & căn hộ hoạt động (dành cho BQT/NV) ---
  const loadReferenceData = useCallback(async () => {
    if (!isStaff) return;
    try {
      const [typesRes, aptsRes] = await Promise.allSettled([
        feeService.getFeeTypes(false),
        apartmentService.getApartments({ isActive: true, page: 0, size: 100 }),
      ]);
      if (typesRes.status === 'fulfilled' && Array.isArray(typesRes.value)) {
        setFeeTypes(typesRes.value);
        if (typesRes.value.length > 0) {
          setSelectedFeeTypeId((prev) => prev || String(typesRes.value[0].id));
          setPriceFeeTypeId((prev) => prev || String(typesRes.value[0].id));
          setPriceValue((prev) => prev || String(typesRes.value[0].defaultUnitPrice ?? ''));
        }
      }
      if (aptsRes.status === 'fulfilled') {
        const list = Array.isArray(aptsRes.value) ? aptsRes.value : aptsRes.value?.items || [];
        setActiveApartments(list);
        if (list.length > 0) {
          setTargetApartmentId((prev) => prev || String(list[0].apartmentId));
        }
      }
    } catch {
      // Lỗi tải danh mục phụ sẽ được phản ánh khi thao tác cụ thể
    }
  }, [isStaff]);

  const loadFeeCampaigns = useCallback(async () => {
    setCampaignsLoading(true);
    setCampaignsError('');
    try {
      const res = await feeService.getFeeCampaigns({
        feeTypeId: filterFeeTypeId || undefined,
        feePeriod: filterPeriod || undefined,
        status: filterCampaignStatus || undefined,
        page: 0,
        size: 50,
      });
      const rows = Array.isArray(res) ? res : res?.items || [];
      setCampaigns(rows);
    } catch (err) {
      setCampaignsError(err.message || 'Không thể tải danh sách đợt thu phí.');
    } finally {
      setCampaignsLoading(false);
    }
  }, [filterFeeTypeId, filterPeriod, filterCampaignStatus]);

  const loadDonationCampaigns = useCallback(async () => {
    setDonationsLoading(true);
    setDonationsError('');
    try {
      const res = await feeService.getDonationCampaigns({
        status: filterDonationStatus || undefined,
        page: 0,
        size: 50,
      });
      const rows = Array.isArray(res) ? res : res?.items || [];
      setDonations(rows);
    } catch (err) {
      setDonationsError(err.message || 'Không thể tải danh sách đợt đóng góp tự nguyện.');
    } finally {
      setDonationsLoading(false);
    }
  }, [filterDonationStatus]);

  useEffect(() => {
    loadReferenceData();
  }, [loadReferenceData]);

  useEffect(() => {
    loadFeeCampaigns();
  }, [loadFeeCampaigns]);

  useEffect(() => {
    loadDonationCampaigns();
  }, [loadDonationCampaigns]);

  // Tự gợi ý tên đợt thu khi chọn loại phí hoặc kỳ thu nếu ô tên đang trống
  useEffect(() => {
    if (!campaignName && selectedFeeType && feePeriod) {
      const [y, m] = feePeriod.split('-');
      if (y && m) {
        setCampaignName(`${selectedFeeType.name} tháng ${m}/${y}`);
      }
    }
  }, [selectedFeeType, feePeriod, campaignName]);

  // Xóa bản xem trước cũ khi người dùng thay đổi tham số tính toán
  useEffect(() => {
    setPreviewData(null);
  }, [selectedFeeTypeId, feePeriod, customUnitPrice, targetMode, targetApartmentId]);

  const handlePeriodInputChange = (nextPeriod) => {
    setFeePeriod(nextPeriod);
    if (/^\d{4}-(0[1-9]|1[0-2])$/.test(nextPeriod)) {
      const dates = getDefaultDatesForPeriod(nextPeriod);
      setCollectionStartDate(dates.start);
      setDueDate(dates.end);
      if (selectedFeeType) {
        const [y, m] = nextPeriod.split('-');
        setCampaignName(`${selectedFeeType.name} tháng ${m}/${y}`);
      }
    }
  };

  // --- Mở Drawer xem chi tiết nghĩa vụ của đợt thu ---
  const openCampaignDetails = async (campaign) => {
    setDetailCampaign(campaign);
    setDetailObligations([]);
    setDetailError('');
    setDetailLoading(true);
    try {
      const res = await feeService.getFeeObligations({ campaignId: campaign.id, page: 0, size: 100 });
      const items = Array.isArray(res) ? res : res?.items || [];
      setDetailObligations(items);
    } catch (err) {
      setDetailError(err.message || 'Không thể tải danh sách nghĩa vụ của đợt thu này.');
    } finally {
      setDetailLoading(false);
    }
  };

  // --- Sửa thông tin đợt thu bắt buộc ---
  const openEditCampaignModal = (campaign) => {
    setEditingCampaign(campaign);
    setEditCampaignName(campaign.campaignName || campaign.title || '');
    setEditCampaignDueDate(campaign.dueDate || '');
    setEditCampaignDesc(campaign.description || '');
    setEditError('');
  };

  const handleSaveCampaignEdit = async (e) => {
    e.preventDefault();
    if (!editingCampaign) return;
    if (!editCampaignName.trim()) {
      setEditError('Tên đợt thu không được để trống.');
      return;
    }
    setEditSubmitting(true);
    setEditError('');
    try {
      await feeService.updateFeeCampaign(editingCampaign.id, {
        campaignName: editCampaignName.trim(),
        dueDate: editCampaignDueDate || undefined,
        description: editCampaignDesc.trim(),
      });
      setEditingCampaign(null);
      show('Đã cập nhật thông tin đợt thu phí.');
      await loadFeeCampaigns();
    } catch (err) {
      setEditError(err.message || 'Cập nhật đợt thu thất bại.');
    } finally {
      setEditSubmitting(false);
    }
  };

  // --- Cập nhật đơn giá mặc định loại phí (chỉ BQT) ---
  const handleUpdateDefaultPrice = async (e) => {
    e.preventDefault();
    if (!priceFeeTypeId) return;
    const parsed = Number(priceValue);
    if (!Number.isFinite(parsed) || parsed <= 0) {
      setPriceError('Đơn giá mặc định phải là số dương.');
      return;
    }
    setPriceSubmitting(true);
    setPriceError('');
    try {
      await feeService.updateDefaultUnitPrice(priceFeeTypeId, parsed);
      setPriceModalOpen(false);
      show('Đã cập nhật đơn giá mặc định thành công.');
      await loadReferenceData();
    } catch (err) {
      setPriceError(err.message || 'Không thể cập nhật đơn giá mặc định.');
    } finally {
      setPriceSubmitting(false);
    }
  };

  // --- Xác nhận thao tác vòng đời (Hủy đợt thu / Kích hoạt, Đóng, Hủy đóng góp) ---
  const requestLifecycleAction = (type, item) => {
    setActionError('');
    if (type === 'CANCEL_FEE') {
      setConfirmAction({
        type,
        item,
        danger: true,
        title: 'Xác nhận hủy đợt thu phí bắt buộc',
        description: `Bạn sắp hủy đợt thu "${item.campaignName || item.title}" (kỳ ${item.feePeriod || item.cyclePeriod}). Toàn bộ nghĩa vụ chưa nộp sẽ chuyển sang trạng thái hủy. Hệ thống sẽ từ chối nếu đã có giao dịch thanh toán hợp lệ.`,
      });
    } else if (type === 'ACTIVATE_DONATION') {
      setConfirmAction({
        type,
        item,
        danger: false,
        title: 'Kích hoạt chiến dịch đóng góp',
        description: `Chuyển chiến dịch "${item.campaignName}" sang trạng thái Đang hoạt động để bắt đầu tiếp nhận đóng góp tự nguyện từ cư dân.`,
      });
    } else if (type === 'CLOSE_DONATION') {
      setConfirmAction({
        type,
        item,
        danger: false,
        title: 'Đóng chiến dịch đóng góp',
        description: `Đóng chiến dịch "${item.campaignName}". Sau khi đóng, chiến dịch ngừng nhận khoản đóng góp mới nhưng vẫn giữ nguyên lịch sử đã tiếp nhận.`,
      });
    } else if (type === 'CANCEL_DONATION') {
      setConfirmAction({
        type,
        item,
        danger: true,
        title: 'Xác nhận hủy chiến dịch đóng góp',
        description: `Bạn có chắc chắn muốn hủy chiến dịch đóng góp "${item.campaignName}" không?`,
      });
    }
  };

  const executeLifecycleAction = async () => {
    if (!confirmAction) return;
    setActionSubmitting(true);
    setActionError('');
    try {
      const { type, item } = confirmAction;
      if (type === 'CANCEL_FEE') {
        await feeService.cancelFeeCampaign(item.id);
        show('Đã hủy đợt thu phí thành công.');
        await loadFeeCampaigns();
      } else if (type === 'ACTIVATE_DONATION') {
        await feeService.activateDonationCampaign(item.id);
        show('Đã kích hoạt chiến dịch đóng góp.');
        await loadDonationCampaigns();
      } else if (type === 'CLOSE_DONATION') {
        await feeService.closeDonationCampaign(item.id);
        show('Đã đóng chiến dịch đóng góp.');
        await loadDonationCampaigns();
      } else if (type === 'CANCEL_DONATION') {
        await feeService.cancelDonationCampaign(item.id);
        show('Đã hủy chiến dịch đóng góp.');
        await loadDonationCampaigns();
      }
      setConfirmAction(null);
    } catch (err) {
      setActionError(err.message || 'Thao tác không thành công.');
    } finally {
      setActionSubmitting(false);
    }
  };

  // --- Xây dựng payload & validate form tạo khoản thu / đóng góp ---
  const buildMandatoryPayload = () => {
    const payload = {
      feeTypeId: String(selectedFeeTypeId),
      campaignName: campaignName.trim(),
      feePeriod: feePeriod.trim(),
      collectionStartDate,
      dueDate,
      description: description.trim() || undefined,
      target:
        targetMode === 'ONE_APARTMENT'
          ? { mode: 'ONE_APARTMENT', apartmentId: String(targetApartmentId) }
          : { mode: 'ALL_ACTIVE' },
    };
    if (customUnitPrice !== '' && customUnitPrice !== null && customUnitPrice !== undefined) {
      payload.customUnitPrice = Number(customUnitPrice);
    }
    return payload;
  };

  const validateMandatoryForm = () => {
    if (!selectedFeeTypeId) return 'Vui lòng chọn loại phí bắt buộc.';
    if (!campaignName.trim()) return 'Tên đợt thu không được để trống.';
    if (!/^\d{4}-(0[1-9]|1[0-2])$/.test(feePeriod.trim())) {
      return 'Kỳ thu phải đúng định dạng YYYY-MM (ví dụ: 2026-11).';
    }
    if (!collectionStartDate || !dueDate) return 'Vui lòng nhập đầy đủ ngày bắt đầu thu và hạn nộp.';
    if (dueDate < collectionStartDate) return 'Hạn nộp không được nhỏ hơn ngày bắt đầu thu.';
    if (customUnitPrice !== '' && (!Number.isFinite(Number(customUnitPrice)) || Number(customUnitPrice) <= 0)) {
      return 'Đơn giá tùy chỉnh phải là số lớn hơn 0.';
    }
    if (targetMode === 'ONE_APARTMENT' && !targetApartmentId) {
      return 'Vui lòng chọn căn hộ áp dụng.';
    }
    return '';
  };

  const validateDonationForm = () => {
    if (!donationName.trim()) return 'Tên chiến dịch đóng góp không được để trống.';
    if (!donationStartDate || !donationEndDate) return 'Vui lòng nhập ngày bắt đầu và ngày kết thúc.';
    if (donationEndDate < donationStartDate) return 'Ngày kết thúc không được nhỏ hơn ngày bắt đầu.';
    if (
      donationTargetAmount !== '' &&
      (!Number.isFinite(Number(donationTargetAmount)) || Number(donationTargetAmount) < 0)
    ) {
      return 'Mục tiêu đóng góp phải là số không âm.';
    }
    return '';
  };

  const handlePreviewFeeCampaign = async () => {
    const errMsg = validateMandatoryForm();
    if (errMsg) {
      setCreateError(errMsg);
      return;
    }
    setPreviewLoading(true);
    setCreateError('');
    try {
      const res = await feeService.previewFeeCampaign(buildMandatoryPayload(), { page: 0, size: 50 });
      setPreviewData(res);
    } catch (err) {
      setPreviewData(null);
      setCreateError(err.message || 'Không thể xem trước đợt thu phí.');
    } finally {
      setPreviewLoading(false);
    }
  };

  const handleOpenCreateConfirm = async () => {
    setCreateError('');
    if (!isVoluntaryMode) {
      const errMsg = validateMandatoryForm();
      if (errMsg) {
        setCreateError(errMsg);
        return;
      }
      // Nếu chưa chạy preview, tự động gọi preview trước để BQT/NV kiểm tra số căn hộ và tổng tiền thật
      if (!previewData) {
        setPreviewLoading(true);
        try {
          const res = await feeService.previewFeeCampaign(buildMandatoryPayload(), { page: 0, size: 50 });
          setPreviewData(res);
          setConfirmCreateOpen(true);
        } catch (err) {
          setCreateError(err.message || 'Không thể kiểm tra dữ liệu xem trước từ hệ thống.');
        } finally {
          setPreviewLoading(false);
        }
        return;
      }
      setConfirmCreateOpen(true);
    } else {
      const errMsg = validateDonationForm();
      if (errMsg) {
        setCreateError(errMsg);
        return;
      }
      setConfirmCreateOpen(true);
    }
  };

  const handleConfirmCreateSubmit = async () => {
    setCreateSubmitting(true);
    setCreateError('');
    try {
      if (!isVoluntaryMode) {
        await feeService.createFeeCampaign(buildMandatoryPayload());
        setConfirmCreateOpen(false);
        setPreviewData(null);
        setDescription('');
        setCustomUnitPrice('');
        setActiveTab('campaigns');
        show('Đã phát hành đợt thu phí bắt buộc và sinh nghĩa vụ cho các căn hộ.');
        await loadFeeCampaigns();
      } else {
        const payload = {
          campaignName: donationName.trim(),
          startDate: donationStartDate,
          endDate: donationEndDate,
          description: donationDescription.trim() || undefined,
          targetAmount: donationTargetAmount !== '' ? Number(donationTargetAmount) : null,
        };
        await feeService.createDonationCampaign(payload);
        setConfirmCreateOpen(false);
        setDonationName('');
        setDonationTargetAmount('');
        setDonationDescription('');
        setActiveTab('donations');
        show('Đã tạo chiến dịch đóng góp tự nguyện (trạng thái Mới tạo).');
        await loadDonationCampaigns();
      }
    } catch (err) {
      setCreateError(err.message || 'Tạo khoản thu không thành công.');
    } finally {
      setCreateSubmitting(false);
    }
  };

  return (
    <div className="space-y-5">
      <PageHeader
        title="Quản lý khoản thu & đóng góp"
        description={
          isStaff
            ? 'Phát hành đợt thu phí bắt buộc theo diện tích căn hộ và quản lý các đợt vận động đóng góp tự nguyện.'
            : 'Tra cứu các đợt thu phí bắt buộc của căn hộ và các chiến dịch đóng góp tự nguyện đang mở.'
        }
        actions={
          isStaff && (
            <>
              {isBqt && feeTypes.length > 0 && (
                <Button
                  variant="secondary"
                  onClick={() => {
                    setPriceError('');
                    const ft = feeTypes.find((x) => String(x.id) === String(priceFeeTypeId)) || feeTypes[0];
                    if (ft) {
                      setPriceFeeTypeId(String(ft.id));
                      setPriceValue(String(ft.defaultUnitPrice ?? ''));
                    }
                    setPriceModalOpen(true);
                  }}
                >
                  Đơn giá mặc định
                </Button>
              )}
              <Button
                onClick={() => {
                  setCreateError('');
                  setActiveTab('create');
                }}
              >
                + Tạo khoản thu / đóng góp
              </Button>
            </>
          )
        }
      />

      {/* Thanh chuyển Tab */}
      <div className="flex flex-wrap w-fit gap-1 rounded-ui border border-line bg-surface p-1">
        <button
          type="button"
          onClick={() => setActiveTab('campaigns')}
          className={`rounded-ui px-4 py-2 text-sm font-semibold transition ${
            activeTab === 'campaigns' ? 'bg-soft text-soft-ink' : 'text-mute hover:text-ink'
          }`}
        >
          Đợt thu phí bắt buộc ({campaigns.length})
        </button>
        <button
          type="button"
          onClick={() => setActiveTab('donations')}
          className={`rounded-ui px-4 py-2 text-sm font-semibold transition ${
            activeTab === 'donations' ? 'bg-soft text-soft-ink' : 'text-mute hover:text-ink'
          }`}
        >
          Đóng góp tự nguyện ({donations.length})
        </button>
        {isStaff && (
          <button
            type="button"
            onClick={() => {
              setCreateError('');
              setActiveTab('create');
            }}
            className={`rounded-ui px-4 py-2 text-sm font-semibold transition ${
              activeTab === 'create' ? 'bg-soft text-soft-ink' : 'text-mute hover:text-ink'
            }`}
          >
            Tạo khoản thu mới
          </button>
        )}
      </div>

      {/* ==================== TAB 1: ĐỢT THU PHÍ BẮT BUỘC ==================== */}
      {activeTab === 'campaigns' && (
        <div className="space-y-4">
          <Card>
            <div className="grid gap-3 p-4 sm:grid-cols-4">
              <div>
                <label className="mb-1 block text-xs font-semibold text-mute">Kỳ thu (YYYY-MM)</label>
                <input
                  type="month"
                  value={filterPeriod}
                  onChange={(e) => setFilterPeriod(e.target.value)}
                  className={inputClass}
                />
              </div>
              {isStaff && (
                <div>
                  <label className="mb-1 block text-xs font-semibold text-mute">Loại phí</label>
                  <select
                    value={filterFeeTypeId}
                    onChange={(e) => setFilterFeeTypeId(e.target.value)}
                    className={inputClass}
                  >
                    <option value="">Tất cả loại phí</option>
                    {feeTypes.map((ft) => (
                      <option key={ft.id} value={ft.id}>
                        {ft.name}
                      </option>
                    ))}
                  </select>
                </div>
              )}
              <div>
                <label className="mb-1 block text-xs font-semibold text-mute">Trạng thái</label>
                <select
                  value={filterCampaignStatus}
                  onChange={(e) => setFilterCampaignStatus(e.target.value)}
                  className={inputClass}
                >
                  <option value="">Tất cả trạng thái</option>
                  <option value="ACTIVE">Đang hoạt động</option>
                  <option value="CLOSED">Hoàn thành</option>
                  <option value="CANCELLED">Hủy bỏ</option>
                </select>
              </div>
              <div className="flex items-end gap-2">
                <Button
                  variant="secondary"
                  onClick={() => {
                    setFilterPeriod('');
                    setFilterFeeTypeId('');
                    setFilterCampaignStatus('');
                  }}
                >
                  Xóa lọc
                </Button>
                <Button variant="secondary" onClick={loadFeeCampaigns} disabled={campaignsLoading}>
                  Làm mới
                </Button>
              </div>
            </div>
          </Card>

          {campaignsError && (
            <Alert tone="bad" title="Lỗi tải danh sách đợt thu phí">
              {campaignsError}
            </Alert>
          )}

          <Card title="Danh sách đợt thu phí bắt buộc">
            {campaignsLoading ? (
              <div className="p-8 text-center text-sm text-mute">Đang tải danh sách đợt thu phí...</div>
            ) : campaigns.length === 0 ? (
              <EmptyState
                title="Chưa có đợt thu phí nào"
                text={
                  isStaff
                    ? 'Nhấn "+ Tạo khoản thu / đóng góp" để xem trước và phát hành đợt thu phí mới.'
                    : 'Căn hộ của bạn hiện chưa có đợt thu phí nào khớp bộ lọc.'
                }
              />
            ) : (
              <div className="overflow-x-auto">
                <table className="min-w-full text-left text-sm">
                  <thead className="bg-canvas text-xs uppercase text-mute">
                    <tr>
                      <th className="px-4 py-3">Mã</th>
                      <th className="px-4 py-3">Tên đợt thu</th>
                      <th className="px-4 py-3">Loại phí</th>
                      <th className="px-4 py-3">Kỳ thu</th>
                      <th className="px-4 py-3">Đơn giá</th>
                      <th className="px-4 py-3">Hạn nộp</th>
                      <th className="px-4 py-3">Số căn</th>
                      <th className="px-4 py-3">Tổng phải thu</th>
                      <th className="px-4 py-3">Trạng thái</th>
                      <th className="px-4 py-3 text-right">Thao tác</th>
                    </tr>
                  </thead>
                  <tbody>
                    {campaigns.map((c) => (
                      <tr key={c.id} className="border-t border-line hover:bg-canvas/50">
                        <td className="px-4 py-3 font-semibold tabular-nums">#{c.id}</td>
                        <td className="px-4 py-3 font-semibold text-ink">
                          {c.campaignName || c.title}
                          {c.description && (
                            <p className="mt-0.5 text-xs font-normal text-mute line-clamp-1">{c.description}</p>
                          )}
                        </td>
                        <td className="px-4 py-3">{c.feeTypeName || '—'}</td>
                        <td className="px-4 py-3 tabular-nums">{c.feePeriod || c.cyclePeriod}</td>
                        <td className="px-4 py-3 tabular-nums">{formatCurrency(c.appliedUnitPrice)}/m²</td>
                        <td className="px-4 py-3 tabular-nums">{formatDate(c.dueDate)}</td>
                        <td className="px-4 py-3 tabular-nums">{c.totalApartments ?? c.apartmentCount ?? 0}</td>
                        <td className="px-4 py-3 font-semibold tabular-nums">{formatCurrency(c.totalAmount)}</td>
                        <td className="px-4 py-3">
                          <Badge value={campaignStatusLabel(c.status)} />
                        </td>
                        <td className="px-4 py-3 text-right">
                          <div className="inline-flex flex-wrap justify-end gap-1.5">
                            <Button size="sm" variant="secondary" onClick={() => openCampaignDetails(c)}>
                              Chi tiết
                            </Button>
                            {isStaff && c.status !== 'CANCELLED' && (
                              <Button size="sm" variant="secondary" onClick={() => openEditCampaignModal(c)}>
                                Sửa
                              </Button>
                            )}
                            {isBqt && c.status !== 'CANCELLED' && (
                              <Button
                                size="sm"
                                variant="danger"
                                onClick={() => requestLifecycleAction('CANCEL_FEE', c)}
                              >
                                Hủy đợt
                              </Button>
                            )}
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </Card>
        </div>
      )}

      {/* ==================== TAB 2: CHIẾN DỊCH ĐÓNG GÓP TỰ NGUYỆN ==================== */}
      {activeTab === 'donations' && (
        <div className="space-y-4">
          <Card>
            <div className="flex flex-wrap items-end justify-between gap-3 p-4">
              <div className="w-full sm:w-64">
                <label className="mb-1 block text-xs font-semibold text-mute">Trạng thái chiến dịch</label>
                <select
                  value={filterDonationStatus}
                  onChange={(e) => setFilterDonationStatus(e.target.value)}
                  className={inputClass}
                >
                  <option value="">Tất cả trạng thái</option>
                  {isStaff && <option value="DRAFT">Mới tạo (Nháp)</option>}
                  <option value="ACTIVE">Đang hoạt động</option>
                  <option value="CLOSED">Hoàn thành (Đã đóng)</option>
                  {isStaff && <option value="CANCELLED">Hủy bỏ</option>}
                </select>
              </div>
              <Button variant="secondary" onClick={loadDonationCampaigns} disabled={donationsLoading}>
                Làm mới
              </Button>
            </div>
          </Card>

          {donationsError && (
            <Alert tone="bad" title="Lỗi tải danh sách đóng góp tự nguyện">
              {donationsError}
            </Alert>
          )}

          <Card title="Danh sách chiến dịch đóng góp tự nguyện">
            {donationsLoading ? (
              <div className="p-8 text-center text-sm text-mute">Đang tải danh sách chiến dịch đóng góp...</div>
            ) : donations.length === 0 ? (
              <EmptyState
                title="Chưa có chiến dịch đóng góp nào"
                text={
                  isStaff
                    ? 'Bạn có thể tạo chiến dịch vận động đóng góp tự nguyện mới ở tab "Tạo khoản thu mới".'
                    : 'Hiện chưa có đợt vận động đóng góp tự nguyện nào đang mở.'
                }
              />
            ) : (
              <div className="overflow-x-auto">
                <table className="min-w-full text-left text-sm">
                  <thead className="bg-canvas text-xs uppercase text-mute">
                    <tr>
                      <th className="px-4 py-3">Mã</th>
                      <th className="px-4 py-3">Tên chiến dịch</th>
                      <th className="px-4 py-3">Thời gian vận động</th>
                      <th className="px-4 py-3">Mục tiêu vận động</th>
                      <th className="px-4 py-3">Trạng thái</th>
                      {isStaff && <th className="px-4 py-3 text-right">Thao tác</th>}
                    </tr>
                  </thead>
                  <tbody>
                    {donations.map((d) => (
                      <tr key={d.id} className="border-t border-line hover:bg-canvas/50">
                        <td className="px-4 py-3 font-semibold tabular-nums">#{d.id}</td>
                        <td className="px-4 py-3 font-semibold text-ink">
                          {d.campaignName}
                          {d.description && (
                            <p className="mt-0.5 text-xs font-normal text-mute line-clamp-1">{d.description}</p>
                          )}
                        </td>
                        <td className="px-4 py-3 tabular-nums">
                          {formatDate(d.startDate)} → {formatDate(d.endDate)}
                        </td>
                        <td className="px-4 py-3 tabular-nums">
                          {d.targetAmount !== null && d.targetAmount !== undefined
                            ? formatCurrency(d.targetAmount)
                            : 'Không giới hạn'}
                        </td>
                        <td className="px-4 py-3">
                          <Badge value={campaignStatusLabel(d.status)} />
                        </td>
                        {isStaff && (
                          <td className="px-4 py-3 text-right">
                            <div className="inline-flex flex-wrap justify-end gap-1.5">
                              {d.status === 'DRAFT' && (
                                <Button
                                  size="sm"
                                  onClick={() => requestLifecycleAction('ACTIVATE_DONATION', d)}
                                >
                                  Kích hoạt
                                </Button>
                              )}
                              {d.status === 'ACTIVE' && (
                                <Button
                                  size="sm"
                                  variant="secondary"
                                  onClick={() => requestLifecycleAction('CLOSE_DONATION', d)}
                                >
                                  Đóng đợt
                                </Button>
                              )}
                              {(d.status === 'DRAFT' || d.status === 'ACTIVE') && (
                                <Button
                                  size="sm"
                                  variant="danger"
                                  onClick={() => requestLifecycleAction('CANCEL_DONATION', d)}
                                >
                                  Hủy
                                </Button>
                              )}
                            </div>
                          </td>
                        )}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </Card>
        </div>
      )}

      {/* ==================== TAB 3: TẠO KHOẢN THU / ĐÓNG GÓP MỚI (BQT / NV) ==================== */}
      {isStaff && activeTab === 'create' && (
        <div className="space-y-5">
          {createError && (
            <Alert tone="bad" title="Không thể thực hiện thao tác">
              {createError}
            </Alert>
          )}

          <div className="grid gap-5 xl:grid-cols-12">
            <Card title="Thông tin khoản thu" className="xl:col-span-7">
              <div className="space-y-4 p-4">
                <div className="flex flex-wrap gap-2">
                  <Button
                    type="button"
                    size="sm"
                    variant={!isVoluntaryMode ? 'primary' : 'secondary'}
                    onClick={() => {
                      setIsVoluntaryMode(false);
                      setCreateError('');
                    }}
                  >
                    Khoản thu bắt buộc
                  </Button>
                  <Button
                    type="button"
                    size="sm"
                    variant={isVoluntaryMode ? 'primary' : 'secondary'}
                    onClick={() => {
                      setIsVoluntaryMode(true);
                      setCreateError('');
                    }}
                  >
                    Đóng góp tự nguyện
                  </Button>
                </div>

                {!isVoluntaryMode ? (
                  <>
                    <div className="grid gap-4 sm:grid-cols-2">
                      <Field label="Loại phí bắt buộc">
                        <select
                          className={inputClass}
                          value={selectedFeeTypeId}
                          onChange={(e) => {
                            const nextId = e.target.value;
                            setSelectedFeeTypeId(nextId);
                            const found = feeTypes.find((x) => String(x.id) === String(nextId));
                            if (found && /^\d{4}-(0[1-9]|1[0-2])$/.test(feePeriod)) {
                              const [y, m] = feePeriod.split('-');
                              setCampaignName(`${found.name} tháng ${m}/${y}`);
                            }
                          }}
                        >
                          {feeTypes.length === 0 && <option value="">Chưa có loại phí</option>}
                          {feeTypes.map((ft) => (
                            <option key={ft.id} value={ft.id}>
                              {ft.name} ({formatNumber(ft.defaultUnitPrice)} ₫/m²)
                            </option>
                          ))}
                        </select>
                      </Field>

                      <Field label="Kỳ thu (YYYY-MM)">
                        <input
                          type="month"
                          className={inputClass}
                          value={feePeriod}
                          onChange={(e) => handlePeriodInputChange(e.target.value)}
                        />
                      </Field>

                      <Field label="Tên đợt thu phí">
                        <input
                          className={inputClass}
                          value={campaignName}
                          onChange={(e) => setCampaignName(e.target.value)}
                          placeholder="Ví dụ: Phí quản lý tháng 11/2026"
                        />
                      </Field>

                      <Field
                        label={`Đơn giá áp dụng (mặc định: ${
                          selectedFeeType ? formatNumber(selectedFeeType.defaultUnitPrice) : '—'
                        } ₫/m²)`}
                      >
                        <input
                          type="number"
                          min="1"
                          step="1"
                          className={inputClass}
                          value={customUnitPrice}
                          onChange={(e) => setCustomUnitPrice(e.target.value)}
                          placeholder="Để trống nếu dùng đơn giá mặc định"
                        />
                      </Field>

                      <Field label="Ngày bắt đầu thu">
                        <input
                          type="date"
                          className={inputClass}
                          value={collectionStartDate}
                          onChange={(e) => setCollectionStartDate(e.target.value)}
                        />
                      </Field>

                      <Field label="Hạn nộp">
                        <input
                          type="date"
                          className={inputClass}
                          value={dueDate}
                          onChange={(e) => setDueDate(e.target.value)}
                        />
                      </Field>
                    </div>

                    <Field label="Ghi chú / Mô tả">
                      <textarea
                        className={`${inputClass} h-20 py-2`}
                        value={description}
                        onChange={(e) => setDescription(e.target.value)}
                        placeholder="Mô tả đợt thu (không bắt buộc)"
                      />
                    </Field>
                  </>
                ) : (
                  <>
                    <Alert tone="info" title="Quy tắc đóng góp tự nguyện">
                      Chiến dịch khởi tạo ở trạng thái Mới tạo (DRAFT), không sinh nghĩa vụ công nợ bắt buộc cho căn hộ.
                      Sau khi tạo, kích hoạt chiến dịch để bắt đầu nhận tiền đóng góp thực tế.
                    </Alert>

                    <div className="grid gap-4 sm:grid-cols-2">
                      <Field label="Tên chiến dịch đóng góp">
                        <input
                          className={inputClass}
                          value={donationName}
                          onChange={(e) => setDonationName(e.target.value)}
                          placeholder="Ví dụ: Quỹ khuyến học chung cư BlueMoon"
                        />
                      </Field>

                      <Field label="Mục tiêu vận động (VNĐ - tùy chọn)">
                        <input
                          type="number"
                          min="0"
                          step="1000"
                          className={inputClass}
                          value={donationTargetAmount}
                          onChange={(e) => setDonationTargetAmount(e.target.value)}
                          placeholder="Để trống nếu không đặt mục tiêu"
                        />
                      </Field>

                      <Field label="Ngày bắt đầu">
                        <input
                          type="date"
                          className={inputClass}
                          value={donationStartDate}
                          onChange={(e) => setDonationStartDate(e.target.value)}
                        />
                      </Field>

                      <Field label="Ngày kết thúc">
                        <input
                          type="date"
                          className={inputClass}
                          value={donationEndDate}
                          onChange={(e) => setDonationEndDate(e.target.value)}
                        />
                      </Field>
                    </div>

                    <Field label="Mô tả chiến dịch">
                      <textarea
                        className={`${inputClass} h-20 py-2`}
                        value={donationDescription}
                        onChange={(e) => setDonationDescription(e.target.value)}
                        placeholder="Mục đích và thông tin kêu gọi đóng góp..."
                      />
                    </Field>
                  </>
                )}
              </div>
            </Card>

            <Card
              title={!isVoluntaryMode ? 'Đối tượng áp dụng & Xem trước' : 'Xác nhận khởi tạo chiến dịch'}
              className="xl:col-span-5"
            >
              <div className="space-y-4 p-4">
                {!isVoluntaryMode ? (
                  <>
                    <div className="space-y-2">
                      <label className="flex items-center gap-2 text-sm font-medium cursor-pointer">
                        <input
                          type="radio"
                          name="targetMode"
                          checked={targetMode === 'ALL_ACTIVE'}
                          onChange={() => setTargetMode('ALL_ACTIVE')}
                        />
                        Tất cả căn hộ đang hoạt động ({activeApartments.length} căn)
                      </label>
                      <label className="flex items-center gap-2 text-sm font-medium cursor-pointer">
                        <input
                          type="radio"
                          name="targetMode"
                          checked={targetMode === 'ONE_APARTMENT'}
                          onChange={() => setTargetMode('ONE_APARTMENT')}
                        />
                        Một căn hộ cụ thể
                      </label>
                    </div>

                    {targetMode === 'ONE_APARTMENT' && (
                      <Field label="Chọn căn hộ áp dụng">
                        <select
                          className={inputClass}
                          value={targetApartmentId}
                          onChange={(e) => setTargetApartmentId(e.target.value)}
                        >
                          {activeApartments.length === 0 && (
                            <option value="">Không có căn hộ đang hoạt động</option>
                          )}
                          {activeApartments.map((apt) => (
                            <option key={apt.apartmentId} value={apt.apartmentId}>
                              {apt.apartmentNumber} — {apt.area} m²
                            </option>
                          ))}
                        </select>
                      </Field>
                    )}

                    <div className="flex flex-col gap-2 sm:flex-row">
                      <Button
                        type="button"
                        variant="secondary"
                        className="flex-1"
                        onClick={handlePreviewFeeCampaign}
                        disabled={previewLoading}
                      >
                        {previewLoading ? 'Đang tính toán...' : 'Xem trước số tiền'}
                      </Button>
                      <Button
                        type="button"
                        className="flex-1"
                        onClick={handleOpenCreateConfirm}
                        disabled={previewLoading}
                      >
                        Phát hành đợt thu
                      </Button>
                    </div>

                    {previewData ? (
                      <div className="space-y-3 rounded-ui border border-line bg-canvas p-3 text-sm">
                        <div className="flex items-center justify-between">
                          <span className="text-mute">Số căn hộ tính phí:</span>
                          <b className="tabular-nums">{previewData.apartmentCount} căn hộ</b>
                        </div>
                        <div className="flex items-center justify-between">
                          <span className="text-mute">Đơn giá áp dụng:</span>
                          <b className="tabular-nums">{formatCurrency(previewData.appliedUnitPrice)}/m²</b>
                        </div>
                        <div className="flex items-center justify-between border-t border-line pt-2">
                          <span className="font-semibold">Tổng phải thu dự kiến:</span>
                          <b className="text-base text-soft-ink tabular-nums">
                            {formatCurrency(previewData.totalAmount)}
                          </b>
                        </div>
                      </div>
                    ) : (
                      <Alert tone="info" title="Xem trước không ghi dữ liệu">
                        Nhấn &ldquo;Xem trước số tiền&rdquo; để backend tính thử công nợ theo diện tích từng căn hộ đang
                        hoạt động trước khi phát hành chính thức.
                      </Alert>
                    )}
                  </>
                ) : (
                  <>
                    <div className="space-y-2 rounded-ui border border-line bg-canvas p-3 text-sm">
                      <div className="flex justify-between">
                        <span className="text-mute">Trạng thái ban đầu:</span>
                        <b>Mới tạo (DRAFT)</b>
                      </div>
                      <div className="flex justify-between">
                        <span className="text-mute">Sinh công nợ căn hộ:</span>
                        <b>Không (0 ₫ công nợ)</b>
                      </div>
                      <div className="flex justify-between">
                        <span className="text-mute">Mục tiêu dự kiến:</span>
                        <b className="tabular-nums">
                          {donationTargetAmount !== ''
                            ? formatCurrency(donationTargetAmount)
                            : 'Không giới hạn'}
                        </b>
                      </div>
                    </div>
                    <Button type="button" className="w-full" onClick={handleOpenCreateConfirm}>
                      Tạo chiến dịch đóng góp
                    </Button>
                  </>
                )}
              </div>
            </Card>
          </div>

          {/* Bảng chi tiết kết quả Preview theo từng căn hộ */}
          {!isVoluntaryMode && previewData && Array.isArray(previewData.items) && (
            <Card title={`Bảng xem trước nghĩa vụ phí (${previewData.apartmentCount} căn hộ)`}>
              {previewData.items.length === 0 ? (
                <EmptyState
                  title="Không có căn hộ hoạt động nào"
                  text="Hiện không có căn hộ đang hoạt động thỏa điều kiện để sinh nghĩa vụ phí."
                />
              ) : (
                <div className="overflow-x-auto">
                  <table className="min-w-full text-left text-sm">
                    <thead className="bg-canvas text-xs uppercase text-mute">
                      <tr>
                        <th className="px-4 py-3">Căn hộ</th>
                        <th className="px-4 py-3">Diện tích snapshot (m²)</th>
                        <th className="px-4 py-3">Đơn giá snapshot</th>
                        <th className="px-4 py-3 text-right">Thành tiền phải thu</th>
                      </tr>
                    </thead>
                    <tbody>
                      {previewData.items.map((item) => (
                        <tr key={item.apartmentId} className="border-t border-line">
                          <td className="px-4 py-2.5 font-semibold">{item.apartmentNumber}</td>
                          <td className="px-4 py-2.5 tabular-nums">{item.areaSnapshot} m²</td>
                          <td className="px-4 py-2.5 tabular-nums">
                            {formatCurrency(item.unitPriceSnapshot)}/m²
                          </td>
                          <td className="px-4 py-2.5 text-right font-semibold tabular-nums">
                            {formatCurrency(item.amountDue)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </Card>
          )}
        </div>
      )}

      {/* ==================== MODAL XÁC NHẬN TẠO ĐỢT THU / ĐÓNG GÓP ==================== */}
      <Modal
        open={confirmCreateOpen}
        title={
          !isVoluntaryMode
            ? 'Xác nhận phát hành đợt thu phí bắt buộc'
            : 'Xác nhận tạo chiến dịch đóng góp tự nguyện'
        }
        onClose={() => !createSubmitting && setConfirmCreateOpen(false)}
        footer={
          <>
            <Button
              variant="secondary"
              onClick={() => setConfirmCreateOpen(false)}
              disabled={createSubmitting}
            >
              Quay lại
            </Button>
            <Button onClick={handleConfirmCreateSubmit} disabled={createSubmitting}>
              {createSubmitting ? 'Đang lưu...' : 'Xác nhận tạo'}
            </Button>
          </>
        }
      >
        <div className="space-y-3 text-sm">
          {createError && (
            <Alert tone="bad" title="Không thể tạo khoản thu">
              {createError}
            </Alert>
          )}

          {!isVoluntaryMode ? (
            <>
              <p>
                Hệ thống sẽ tạo đợt thu <b>{campaignName}</b> (kỳ <b>{feePeriod}</b>) và sinh nghĩa vụ phí trong
                cùng một giao dịch cho các căn hộ mục tiêu:
              </p>
              {previewData && (
                <div className="space-y-1.5 rounded-ui border border-line bg-canvas p-3">
                  <div className="flex justify-between">
                    <span className="text-mute">Số căn hộ áp dụng:</span>
                    <b>{previewData.apartmentCount} căn hộ</b>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-mute">Đơn giá chốt (snapshot):</span>
                    <b>{formatCurrency(previewData.appliedUnitPrice)}/m²</b>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-mute">Hạn nộp:</span>
                    <b>{formatDate(dueDate)}</b>
                  </div>
                  <div className="flex justify-between border-t border-line pt-1.5">
                    <span className="font-semibold">Tổng phải thu:</span>
                    <b className="text-soft-ink">{formatCurrency(previewData.totalAmount)}</b>
                  </div>
                </div>
              )}
              <Alert tone="warn" title="Lưu ý nghiệp vụ">
                Sau khi tạo, loại phí, kỳ thu và đơn giá/diện tích snapshot không thể chỉnh sửa nhằm bảo toàn dữ liệu kế
                toán.
              </Alert>
            </>
          ) : (
            <div className="space-y-2">
              <p>
                Tạo chiến dịch đóng góp tự nguyện <b>{donationName}</b> từ ngày{' '}
                <b>{formatDate(donationStartDate)}</b> đến <b>{formatDate(donationEndDate)}</b>.
              </p>
              <p className="text-mute">
                Mục tiêu:{' '}
                <b>
                  {donationTargetAmount !== ''
                    ? formatCurrency(donationTargetAmount)
                    : 'Không giới hạn'}
                </b>
              </p>
            </div>
          )}
        </div>
      </Modal>

      {/* ==================== MODAL XÁC NHẬN VÒNG ĐỜI (HỦY / KÍCH HOẠT / ĐÓNG) ==================== */}
      <Modal
        open={!!confirmAction}
        title={confirmAction?.title || 'Xác nhận thao tác'}
        onClose={() => !actionSubmitting && setConfirmAction(null)}
        footer={
          <>
            <Button
              variant="secondary"
              onClick={() => setConfirmAction(null)}
              disabled={actionSubmitting}
            >
              Đóng
            </Button>
            <Button
              variant={confirmAction?.danger ? 'danger' : 'primary'}
              onClick={executeLifecycleAction}
              disabled={actionSubmitting}
            >
              {actionSubmitting ? 'Đang xử lý...' : 'Xác nhận thực hiện'}
            </Button>
          </>
        }
      >
        <div className="space-y-3 text-sm">
          {actionError && (
            <Alert tone="bad" title="Thao tác bị từ chối">
              {actionError}
            </Alert>
          )}
          <p>{confirmAction?.description}</p>
        </div>
      </Modal>

      {/* ==================== MODAL SỬA ĐỢT THU PHÍ BẮT BUỘC ==================== */}
      <Modal
        open={!!editingCampaign}
        title={`Cập nhật đợt thu #${editingCampaign?.id ?? ''}`}
        onClose={() => !editSubmitting && setEditingCampaign(null)}
        footer={
          <>
            <Button
              variant="secondary"
              onClick={() => setEditingCampaign(null)}
              disabled={editSubmitting}
            >
              Hủy
            </Button>
            <Button onClick={handleSaveCampaignEdit} disabled={editSubmitting}>
              {editSubmitting ? 'Đang lưu...' : 'Lưu thay đổi'}
            </Button>
          </>
        }
      >
        <form onSubmit={handleSaveCampaignEdit} className="space-y-4">
          {editError && (
            <Alert tone="bad" title="Không thể cập nhật">
              {editError}
            </Alert>
          )}
          <Field label="Tên đợt thu">
            <input
              className={inputClass}
              value={editCampaignName}
              onChange={(e) => setEditCampaignName(e.target.value)}
            />
          </Field>
          <Field label="Hạn nộp">
            <input
              type="date"
              className={inputClass}
              value={editCampaignDueDate}
              onChange={(e) => setEditCampaignDueDate(e.target.value)}
            />
          </Field>
          <Field label="Mô tả / Ghi chú">
            <textarea
              className={`${inputClass} h-20 py-2`}
              value={editCampaignDesc}
              onChange={(e) => setEditCampaignDesc(e.target.value)}
            />
          </Field>
        </form>
      </Modal>

      {/* ==================== MODAL ĐƠN GIÁ MẶC ĐỊNH (CHỈ BQT) ==================== */}
      <Modal
        open={priceModalOpen}
        title="Cập nhật đơn giá phí mặc định (BQT)"
        onClose={() => !priceSubmitting && setPriceModalOpen(false)}
        footer={
          <>
            <Button
              variant="secondary"
              onClick={() => setPriceModalOpen(false)}
              disabled={priceSubmitting}
            >
              Đóng
            </Button>
            <Button onClick={handleUpdateDefaultPrice} disabled={priceSubmitting}>
              {priceSubmitting ? 'Đang cập nhật...' : 'Lưu đơn giá'}
            </Button>
          </>
        }
      >
        <form onSubmit={handleUpdateDefaultPrice} className="space-y-4">
          {priceError && (
            <Alert tone="bad" title="Lỗi cập nhật đơn giá">
              {priceError}
            </Alert>
          )}
          <Alert tone="info" title="Phạm vi ảnh hưởng">
            Đơn giá mặc định mới chỉ áp dụng cho các đợt thu phát hành trong tương lai, không làm thay đổi các đợt thu đã
            tạo trước đó.
          </Alert>
          <Field label="Loại phí">
            <select
              className={inputClass}
              value={priceFeeTypeId}
              onChange={(e) => {
                const id = e.target.value;
                setPriceFeeTypeId(id);
                const ft = feeTypes.find((x) => String(x.id) === String(id));
                if (ft) setPriceValue(String(ft.defaultUnitPrice ?? ''));
              }}
            >
              {feeTypes.map((ft) => (
                <option key={ft.id} value={ft.id}>
                  {ft.name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Đơn giá mặc định mới (VNĐ/m²/tháng)">
            <input
              type="number"
              min="1"
              step="1"
              className={inputClass}
              value={priceValue}
              onChange={(e) => setPriceValue(e.target.value)}
            />
          </Field>
        </form>
      </Modal>

      {/* ==================== DRAWER CHI TIẾT ĐỢT THU & CÔNG NỢ CĂN HỘ ==================== */}
      <Drawer
        open={!!detailCampaign}
        title={
          detailCampaign
            ? `${detailCampaign.campaignName || detailCampaign.title} (${detailCampaign.feePeriod || detailCampaign.cyclePeriod})`
            : 'Chi tiết đợt thu'
        }
        onClose={() => setDetailCampaign(null)}
      >
        {detailCampaign && (
          <div className="space-y-4 text-sm">
            <div className="space-y-2 rounded-ui border border-line bg-canvas p-3">
              <div className="flex justify-between">
                <span className="text-mute">Loại phí:</span>
                <b>{detailCampaign.feeTypeName || '—'}</b>
              </div>
              <div className="flex justify-between">
                <span className="text-mute">Đơn giá áp dụng:</span>
                <b className="tabular-nums">{formatCurrency(detailCampaign.appliedUnitPrice)}/m²</b>
              </div>
              <div className="flex justify-between">
                <span className="text-mute">Hạn nộp:</span>
                <b className="tabular-nums">{formatDate(detailCampaign.dueDate)}</b>
              </div>
              <div className="flex justify-between">
                <span className="text-mute">Trạng thái đợt thu:</span>
                <Badge value={campaignStatusLabel(detailCampaign.status)} />
              </div>
            </div>

            {detailError && (
              <Alert tone="bad" title="Không tải được nghĩa vụ phí">
                {detailError}
              </Alert>
            )}

            <h3 className="font-bold text-ink">
              Danh sách nghĩa vụ phí ({detailObligations.length})
            </h3>

            {detailLoading ? (
              <p className="py-6 text-center text-mute">Đang tải danh sách nghĩa vụ phí...</p>
            ) : detailObligations.length === 0 ? (
              <EmptyState title="Không có nghĩa vụ phí" text="Chưa có bản ghi nghĩa vụ nào trong đợt thu này." />
            ) : (
              <div className="overflow-x-auto rounded-ui border border-line">
                <table className="min-w-full text-left text-xs">
                  <thead className="bg-canvas uppercase text-mute">
                    <tr>
                      <th className="px-3 py-2.5">Căn hộ</th>
                      <th className="px-3 py-2.5">Diện tích</th>
                      <th className="px-3 py-2.5">Phải thu</th>
                      <th className="px-3 py-2.5">Trạng thái</th>
                    </tr>
                  </thead>
                  <tbody>
                    {detailObligations.map((ob) => (
                      <tr key={ob.id} className="border-t border-line">
                        <td className="px-3 py-2 font-semibold">{ob.apartmentNumber || `#${ob.apartmentId}`}</td>
                        <td className="px-3 py-2 tabular-nums">{ob.areaSnapshot} m²</td>
                        <td className="px-3 py-2 font-semibold tabular-nums">{formatCurrency(ob.amountDue)}</td>
                        <td className="px-3 py-2">
                          <Badge value={obligationStatusLabel(ob.paymentStatus)} />
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        )}
      </Drawer>

      <Toast message={message} />
    </div>
  );
}

export default FeesPage;
